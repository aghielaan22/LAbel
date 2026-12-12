import {savedSessions} from "./space-sessions.mjs";
import {notifySpacePartner, pushConfigured, registerPush} from "./space-push.mjs";
import {readBoundedBody} from "./request-body.mjs";
import {spacePair} from "./space-pair.mjs";
import {spaceMedia} from "./space-media.mjs";

const keyPattern = /^[0-9a-f]{64}$/;
const invitePattern = /^PS-[0-9a-f]{32}$/;
const inviteLifetime = 24 * 60 * 60 * 1000;

export async function accountId(request) {
  const bearer = request.headers.get("Authorization");
  const key = bearer?.startsWith("Bearer ") ? bearer.slice(7) : "";
  if (!keyPattern.test(key)) return null;
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(key));
  return Array.from(new Uint8Array(digest), byte => byte.toString(16).padStart(2, "0")).join("");
}

export function spaceError(status, error) {
  return Response.json({error}, {status, headers: {"Cache-Control": "no-store"}});
}

function json(data) {
  return Response.json(data, {headers: {"Cache-Control": "no-store"}});
}

export class PrivateSpaces {
  constructor(state, env) {
    this.state = state;
    this.rooms = env.ROOMS;
    this.env = env;
  }

  async fetch(request) {
    const path = new URL(request.url).pathname;
    const storage = this.state.storage;
    // Only StudioRoom can call this internal endpoint via its Durable Object binding.
    if (path === "/_notify-private" && request.method === "POST") {
      const {sender, recipient, session} = await request.json();
      const space = await this.find(storage, sender);
      if (space?.session?.id === session && space.partner &&
          recipient === (space.owner === sender ? space.partner : space.owner)) {
        await notifySpacePartner(storage, this.env, recipient, "chat");
      }
      return new Response(null, {status: 204});
    }
    const user = request.headers.get("X-Label-Account");
    if (!keyPattern.test(user ?? "")) return spaceError(401, "Sign in to Private Space.");
    if (path === "/space/push" && request.method === "POST") {
      const body = await readBoundedBody(request, 8192).catch(() => null);
      let data = null;
      if (body) {
        try {
          data = JSON.parse(new TextDecoder().decode(body));
        } catch {
          return spaceError(400, "Invalid notification registration.");
        }
      }
      return registerPush(storage, user, data, pushConfigured(this.env));
    }
    if (path === "/space" && request.method === "GET") {
      return json({space: this.view(await this.find(storage, user), user)});
    }
    if (path === "/space/media" || path.startsWith("/space/media/")) {
      const space = await this.find(storage, user);
      if (!space) return spaceError(403, "Join a space before opening its media.");
      return spaceMedia(request, storage, space.id);
    }
    if (path === "/space/mixtape" || path.startsWith("/space/mixtape/")) {
      return this.mixtape(request, storage, user, path);
    }
    if (path === "/space/sessions" || path.startsWith("/space/sessions/")) {
      return savedSessions(request, path, storage, await this.find(storage, user), this.rooms);
    }
    if (path.startsWith("/space/pair/")) {
      const space = await this.find(storage, user);
      if (!space?.partner) return spaceError(403, "Pair with your partner first.");
      return spacePair(request, storage, space, user);
    }
    if (request.method !== "POST") return spaceError(404, "Private Space action not found.");
    if (path === "/space/listen") {
      const result = await this.state.blockConcurrencyWhile(async () => {
        try {
          return await this.listen(user);
        } catch {
          return {response: spaceError(503, "Couldn't open your private Studio. Try again.")};
        }
      });
      if (result.notify) this.state.waitUntil(
        notifySpacePartner(storage, this.env, result.notify, "listen").catch(() => {})
      );
      return result.response;
    }

    const input = await request.json().catch(() => null);
    return storage.transaction(async tx => {
      const space = await this.find(tx, user);
      switch (path) {
        case "/space/create": {
          if (space) return spaceError(409, "This account already has a space.");
          const name = typeof input?.name === "string" ? input.name.trim() : "";
          if (!name || name.length > 40) return spaceError(400, "Enter a name of 1 to 40 characters.");
          const created = {id: crypto.randomUUID(), name, owner: user};
          await tx.put("space:" + created.id, created);
          await tx.put("member:" + user, created.id);
          return json({space: this.view(created, user)});
        }
        case "/space/invite": {
          if (!space || space.owner !== user) return spaceError(403, "Only the owner can invite a partner.");
          if (space.partner) return spaceError(409, "This space already has two members.");
          if (space.invite) await tx.delete("invite:" + space.invite.code);
          const code = "PS-" + crypto.randomUUID().replaceAll("-", "");
          const expiresAt = Date.now() + inviteLifetime;
          space.invite = {code, expiresAt};
          await tx.put("space:" + space.id, space);
          await tx.put("invite:" + code, space.id);
          return json({space: this.view(space, user)});
        }
        case "/space/join": {
          if (space) return spaceError(409, "This account already has a space.");
          const code = typeof input?.code === "string" ? input.code.trim() : "";
          if (!invitePattern.test(code)) return spaceError(404, "This invite is invalid or has expired.");
          const id = await tx.get("invite:" + code);
          const target = id && await tx.get("space:" + id);
          if (!target || target.partner || target.invite?.code !== code ||
              target.invite.expiresAt <= Date.now()) {
            return spaceError(404, "This invite is invalid or has expired.");
          }
          target.partner = user;
          delete target.invite;
          await tx.put("space:" + id, target);
          await tx.put("member:" + user, id);
          await tx.delete("invite:" + code);
          return json({space: this.view(target, user)});
        }
        default:
          return spaceError(404, "Private Space action not found.");
      }
    });
  }

  async mixtape(request, storage, user, path) {
    const space = await this.find(storage, user);
    if (!space?.partner) return spaceError(403, "Pair with your partner to open Our Mixtape.");

    const key = "mixtape:" + space.id;
    const root = "/space/mixtape";
    if (path === root && request.method === "GET") {
      return json({tracks: await storage.get(key) ?? []});
    }

    if (path === root && request.method === "POST") {
      const body = await readBoundedBody(request, 8192).catch(() => null);
      if (!body) return spaceError(400, "Send a song and an optional note.");
      let input;
      try {
        input = JSON.parse(new TextDecoder().decode(body));
      } catch {
        return spaceError(400, "Send a valid song.");
      }
      const track = mixtapeTrack(input);
      if (!track) return spaceError(400, "Choose a YouTube song and keep the note within 160 characters.");
      return storage.transaction(async tx => {
        const tracks = await tx.get(key) ?? [];
        if (tracks.some(entry => entry.videoId === track.videoId)) return json({tracks});
        if (tracks.length >= 50) return spaceError(409, "Our Mixtape is full. Remove a song to make room.");
        const updated = [{id: crypto.randomUUID(), ...track}, ...tracks];
        await tx.put(key, updated);
        return json({tracks: updated});
      });
    }

    const id = /^\/space\/mixtape\/([a-f0-9-]{36})$/.exec(path)?.[1];
    if (id && request.method === "DELETE") {
      return storage.transaction(async tx => {
        const tracks = await tx.get(key) ?? [];
        const updated = tracks.filter(entry => entry.id !== id);
        if (updated.length !== tracks.length) await tx.put(key, updated);
        return json({tracks: updated});
      });
    }
    return spaceError(404, "Our Mixtape action not found.");
  }

  async find(storage, member) {
    const id = await storage.get("member:" + member);
    return id ? storage.get("space:" + id) : undefined;
  }

  view(space, user) {
    if (!space) return null;
    const owner = space.owner === user;
    return {
      name: space.name,
      isOwner: owner,
      hasPartner: Boolean(space.partner),
      invite: owner && space.invite?.expiresAt > Date.now() ? space.invite.code : null
    };
  }

  async listen(user) {
    const storage = this.state.storage;
    const space = await this.find(storage, user);
    if (!space?.partner) return {response: spaceError(409, "Join your partner before starting a private Studio.")};
    if (space.session) {
      const room = this.rooms.get(this.rooms.idFromName(space.session.code));
      const response = await room.fetch(new Request(
        "https://studio.internal/status?session=" + space.session.id
      ));
      if (response.ok) return {response: json({code: space.session.code, isHost: space.session.host === user})};
      if (response.status !== 404) return {response: spaceError(503, "Couldn't check your private Studio. Try again.")};
    }

    const id = crypto.randomUUID();
    const response = await allocateStudio(this.rooms, {
      session: id,
      host: user,
      members: [space.owner, space.partner]
    });
    if (!response.ok) return {response: spaceError(503, "Couldn't open your private Studio. Try again.")};
    const {code} = await response.json();
    space.session = {id, code, host: user};
    await storage.put("space:" + space.id, space);
    return {response: json({code, isHost: true}), notify: space.owner === user ? space.partner : space.owner};
  }
}

function mixtapeTrack(input) {
  const videoId = typeof input?.videoId === "string" ? input.videoId : "";
  const title = typeof input?.title === "string" ? input.title.trim().slice(0, 200) : "";
  const artist = typeof input?.artist === "string" ? input.artist.trim().slice(0, 200) : "";
  const note = typeof input?.note === "string" ? input.note.trim() : "";
  if (!/^[a-zA-Z0-9_-]{11}$/.test(videoId) || !title || note.length > 160) return null;
  return {videoId, title, artist, note};
}

const alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

export async function allocateStudio(rooms, privateSession) {
  for (let attempt = 0; attempt < 5; attempt++) {
    let code = "";
    while (code.length < 6) {
      for (const byte of crypto.getRandomValues(new Uint8Array(8))) {
        const index = byte & 31;
        if (index < alphabet.length) code += alphabet[index];
        if (code.length === 6) break;
      }
    }
    const room = rooms.get(rooms.idFromName(code));
    const response = await room.fetch(new Request("https://studio.internal/create", {
      method: "POST",
      body: privateSession ? JSON.stringify(privateSession) : undefined
    }));
    if (response.ok) return Response.json({code, ...await response.json()});
    if (response.status !== 409) return response;
  }
  return new Response("Couldn't allocate a Studio code", {status: 503});
}
