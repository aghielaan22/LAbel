const googleTokenUrl = "https://oauth2.googleapis.com/token";
const scope = "https://www.googleapis.com/auth/firebase.messaging";
const credentialsCache = new Map();
const quietPeriod = {chat: 12_000, listen: 60_000};
export function pushConfigured(env) {
  return Boolean(env?.LABEL_FCM_SERVICE_ACCOUNT);
}

const base64url = bytes => btoa(String.fromCharCode(...bytes))
  .replaceAll("+", "-").replaceAll("/", "_").replace(/=+$/, "");
const encode = value => base64url(new TextEncoder().encode(JSON.stringify(value)));

async function googleAccess(credentials, now) {
  const header = encode({alg: "RS256", typ: "JWT"});
  const claim = encode({
    iss: credentials.client_email, scope, aud: googleTokenUrl, iat: now, exp: now + 3_600
  });
  const pem = credentials.private_key.replace(/-----\w+ PRIVATE KEY-----|\s/g, "");
  const key = await crypto.subtle.importKey(
    "pkcs8", Uint8Array.from(atob(pem), letter => letter.charCodeAt(0)),
    {name: "RSASSA-PKCS1-v1_5", hash: "SHA-256"}, false, ["sign"]
  );
  const assertion = header + "." + claim;
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(assertion));
  const response = await fetch(googleTokenUrl, {
    method: "POST", signal: AbortSignal.timeout(6000),
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: assertion + "." + base64url(new Uint8Array(signature))
    })
  });
  if (!response.ok) throw new Error("Push authorization failed");
  const {access_token, expires_in} = await response.json();
  if (typeof access_token !== "string") throw new Error("Push authorization returned no token");
  return {access: access_token, expires: now + (Number(expires_in) || 3600) - 60};
}

async function fcmCredentials(env) {
  const secret = env.LABEL_FCM_SERVICE_ACCOUNT;
  const data = JSON.parse(secret);
  const {project_id: project, client_email: email, private_key: privateKey} = data;
  if (!/^[a-z][a-z0-9-]{3,62}$/.test(project ?? "") || !email || !privateKey) {
    throw new Error("Push credentials are incomplete");
  }
  const now = Math.floor(Date.now() / 1000);
  const cached = credentialsCache.get(email);
  if (cached && cached.expires > now) return {project, ...cached};
  const access = await googleAccess(data, now);
  credentialsCache.set(email, access);
  return {project, ...access};
}

async function sendFcm(env, device, kind) {
  const {project, access} = await fcmCredentials(env);
  const endpoint = "https://fcm.googleapis.com/v1/projects/" + project + "/messages:send";
  const response = await fetch(endpoint, {
    method: "POST",
    signal: AbortSignal.timeout(6000),
    headers: {Authorization: "Bearer " + access, "Content-Type": "application/json"},
    body: JSON.stringify({
      message: {
        token: device.token,
        data: {kind, device: device.id},
        android: {priority: "HIGH", ttl: kind === "listen" ? "300s" : "900s"}
      }
    })
  });
  if (response.ok) return true;
  const failure = await response.json().catch(() => null);
  if (failure?.error?.details?.some(detail => detail.errorCode === "UNREGISTERED")) return false;
  throw new Error("Push delivery request failed");
}

export async function registerPush(storage, account, data, ready) {
  const id = data?.device;
  const token = data?.token;
  if (!/^[a-f0-9-]{36}$/.test(id ?? "") ||
      (token !== null && (typeof token !== "string" || !/^[A-Za-z0-9_:\-.]{20,4096}$/.test(token)))) {
    return Response.json({error: "Invalid notification registration."}, {status: 400});
  }
  const key = "push:" + account;
  if (!ready && token !== null) return Response.json({enabled: false});
  await storage.transaction(async tx => {
    const devices = (await tx.get(key) ?? []).filter(item => item.id !== id && item.token !== token);
    if (token !== null) devices.push({id, token});
    if (devices.length) await tx.put(key, devices.slice(-4));
    else await tx.delete(key);
  });
  return Response.json({enabled: ready && token !== null});
}

export function shouldAlertChat(sockets, recipient, now) {
  return !sockets.some(socket => {
    if (socket.readyState !== 1) return false;
    const peer = socket.deserializeAttachment();
    return peer?.account === recipient && (peer.chatVisibleUntil ?? 0) > now;
  });
}

export async function notifySpacePartner(storage, env, recipient, kind, deliver = sendFcm) {
  if (!pushConfigured(env) || !Object.hasOwn(quietPeriod, kind)) return;
  const deviceKey = "push:" + recipient;
  const rateKey = "push-rate:" + kind + ":" + recipient;
  const now = Date.now();
  const devices = await storage.transaction(async tx => {
    const last = await tx.get(rateKey);
    if (last != null && now - last < quietPeriod[kind]) return [];
    const enrolled = await tx.get(deviceKey) ?? [];
    if (enrolled.length) await tx.put(rateKey, now);
    return enrolled;
  });
  const attempts = await Promise.allSettled(devices.map(device => deliver(env, device, kind)));
  const stale = devices.filter((_, index) => attempts[index].status === "fulfilled" && !attempts[index].value);
  if (stale.length) await storage.transaction(async tx => {
    const active = (await tx.get(deviceKey) ?? []).filter(device =>
      !stale.some(old => old.id === device.id && old.token === device.token)
    );
    if (active.length) await tx.put(deviceKey, active);
    else await tx.delete(deviceKey);
  });
}
