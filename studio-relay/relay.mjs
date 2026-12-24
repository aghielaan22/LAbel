import {appendStudioTrack, sessionTrack} from "./space-sessions.mjs";
import {shouldAlertChat} from "./space-push.mjs";
import {accountId, allocateStudio, spaceError} from "./private-spaces.mjs";
export {PrivateSpaces} from "./private-spaces.mjs";

const codePattern = /^[A-HJ-KM-NP-Z2-9]{6}$/;
const day = 24 * 60 * 60 * 1000;
const stickers = new Set(["love", "fire", "dance", "cry", "star", "headphones"]);
const maxHistory = 80;
const petIdPattern = /^[A-Z_]{1,24}$/;

function sanitizePet(raw) {
  if (!raw || typeof raw !== "object") return null;
  const species = typeof raw.species === "string" ? raw.species.trim().toUpperCase() : "";
  if (!petIdPattern.test(species)) return null;
  const name = typeof raw.name === "string" ? raw.name.trim().slice(0, 20) : "";
  const cleanField = (val, fallback) => {
    const v = typeof val === "string" ? val.trim().toUpperCase() : "";
    return petIdPattern.test(v) ? v : fallback;
  };
  return {
    name: name || "Pet",
    species,
    stage: cleanField(raw.stage, "HATCHLING"),
    colorMode: cleanField(raw.colorMode, "NATURAL"),
    accessory: cleanField(raw.accessory, "NONE"),
    mood: cleanField(raw.mood, "OKAY")
  };
}

export default {
  async fetch(request, env) {
    const {pathname} = new URL(request.url);
    if (env.STUDIO_KEY && request.headers.get("X-Studio-Key") !== env.STUDIO_KEY) {
      return new Response("Invalid server key", {status: 401});
    }
    if (pathname === "/health" && request.method === "GET") {
      return Response.json({ok: true, chat: true, privateSpaces: true, spaceMedia: true, spaceMixtape: true, savedSessions: true});
    }
    if (pathname === "/create" && request.method === "POST") {
      return allocateStudio(env.ROOMS);
    }
    if (pathname === "/space" || pathname.startsWith("/space/")) {
      const account = await accountId(request);
      if (!account) return spaceError(401, "Sign in to Private Space.");
      const headers = new Headers(request.headers);
      headers.delete("Authorization");
      headers.delete("X-Studio-Key");
      headers.set("X-Label-Account", account);
      const spaces = env.SPACES.get(env.SPACES.idFromName("private-spaces"));
      return spaces.fetch(new Request(request, {headers}));
    }
    const code = pathname.startsWith("/ws/") ? pathname.slice(4) : "";
    if (!codePattern.test(code) || request.method !== "GET") {
      return new Response("Studio not found", {status: 404});
    }
    const room = env.ROOMS.get(env.ROOMS.idFromName(code));
    const headers = new Headers(request.headers);
    headers.delete("X-Label-Account");
    headers.delete("Authorization");
    const account = await accountId(request);
    if (account) headers.set("X-Label-Account", account);
    return room.fetch(new Request(request, {headers}));
  }
};

export class StudioRoom {
  constructor(state, env = {}) {
    this.state = state;
    this.spaces = env.SPACES;
    this.playbackQueue = [];
    this.playbackHash = null;
    state.blockConcurrencyWhile(async () => {
      this.room = await state.storage.get("room");
      this.messages = await state.storage.get("chat") ?? [];
      this.played = await state.storage.get("played") ?? {tracks: [], revision: 0};
    });
  }

  async fetch(request) {
    const url = new URL(request.url);
    if (url.pathname === "/create" && request.method === "POST") {
      if (this.room) return new Response("Code in use", {status: 409});
      const privateSession = request.body ? await request.json() : null;
      if (this.room) return new Response("Code in use", {status: 409});
      const hostToken = privateSession ? null : crypto.randomUUID();
      this.room = {hostToken, createdAt: Date.now(), privateSession};
      this.played = {tracks: [], revision: 0};
      this.playbackQueue = [];
      this.playbackHash = null;
      await this.state.storage.put("room", this.room);
      return Response.json(privateSession ? {} : {hostToken});
    }

    if (url.pathname === "/status" && request.method === "GET") {
      const session = url.searchParams.get("session");
      const active = session !== null && this.room?.privateSession?.session === session;
      return new Response(null, {status: active ? 204 : 404});
    }
    if (url.pathname === "/played" && request.method === "GET") {
      const session = url.searchParams.get("session");
      if (!session || session !== this.room?.privateSession?.session) return new Response(null, {status: 404});
      return Response.json({...this.played, createdAt: this.room.createdAt});
    }
    if (!this.room) return new Response("Studio not found", {status: 404});
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("WebSocket required", {status: 426});
    }
    const account = request.headers.get("X-Label-Account");
    const privateSession = this.room.privateSession;
    const token = url.searchParams.get("token");
    if (privateSession ? !privateSession.members.includes(account) : token && token !== this.room.hostToken) {
      return new Response("Studio access denied", {status: 403});
    }
    const host = privateSession ? privateSession.host === account : Boolean(token);
    const [client, socket] = Object.values(new WebSocketPair());
    for (const existing of this.state.getWebSockets()) {
      const member = existing.deserializeAttachment();
      if (member && (privateSession ? member.account === account : host && member.host)) {
        this.send(existing, {t: "ended"});
        existing.serializeAttachment(null);
        existing.close(1000, "Member reconnected");
      }
    }
    const profile = {
      id: crypto.randomUUID(),
      name: (url.searchParams.get("name") ?? "").trim().slice(0, 24) || "Guest",
      host,
      account: privateSession ? account : null,
      lastChatAt: 0,
      lastWaveAt: 0,
      pet: null
    };
    this.state.acceptWebSocket(socket);
    socket.serializeAttachment(profile);

    const members = this.members();
    this.send(socket, {t: "hello", you: profile.id, members});
    this.send(socket, this.chatSnapshot(Date.now()));
    this.broadcast({t: "members", list: members});
    if (host) this.broadcast({t: "host_back"}, socket);
    else if (members.some(member => member.host)) this.toHost({t: "need_state"});
    else this.send(socket, {t: "host_away"});
    return new Response(null, {status: 101, webSocket: client});
  }

  members() {
    return this.state.getWebSockets()
      .filter(socket => socket.readyState === 1)
      .map(socket => socket.deserializeAttachment())
      .filter(Boolean)
      .map(({id, name, host, pet}) => pet ? ({id, name, host, pet}) : ({id, name, host}));
  }

  send(socket, message) {
    if (socket.readyState === 1) socket.send(JSON.stringify(message));
  }

  broadcast(message, except = null) {
    for (const socket of this.state.getWebSockets()) {
      if (socket !== except && socket.deserializeAttachment()) this.send(socket, message);
    }
  }

  toHost(message) {
    for (const socket of this.state.getWebSockets()) {
      if (socket.deserializeAttachment()?.host) this.send(socket, message);
    }
  }

  chatSnapshot(now) {
    const window = this.chatWindow(now);
    return {t: "chat_state", ...window, s: now,
      messages: this.messages.filter(message => message.at >= window.startsAt)};
  }

  chatWindow(now) {
    const startsAt = this.room.createdAt + Math.floor(Math.max(0, now - this.room.createdAt) / day) * day;
    return {startsAt, resetsAt: startsAt + day};
  }

  async webSocketMessage(socket, raw) {
    const member = socket.deserializeAttachment();
    if (!member || !this.room || typeof raw !== "string" || raw.length > 512_000) return;
    let data;
    try {
      data = JSON.parse(raw);
    } catch {
      return;
    }
    const now = Date.now();
    switch (data?.t) {
      case "ping":
        this.send(socket, {t: "pong", c: data.c, s: now});
        break;
      case "need_state":
        if (!member.host) this.toHost({t: "need_state"});
        break;
      case "state":
      case "beat":
        if (member.host) {
          this.broadcast({...data, s: now}, socket);
          if (this.room.privateSession) await this.recordPlayback(data);
        }
        break;
      case "suggest":
        if (!member.host) this.toHost({t: "suggest", song: data.song, from: member.name});
        break;
      case "chat_sync":
        this.send(socket, this.chatSnapshot(now));
        break;
      case "chat_presence":
        if (member.account) {
          socket.serializeAttachment({...member, chatVisibleUntil: data.visible === true ? now + 20_000 : 0});
        }
        break;
      case "chat_send":
        await this.addMessage(socket, member, data, now);
        break;
      case "pet_update": {
        const pet = sanitizePet(data.pet);
        if (pet) {
          socket.serializeAttachment({...member, pet});
          this.broadcast({t: "members", list: this.members()});
        }
        break;
      }
      case "pet_wave": {
        if (now - (member.lastWaveAt ?? 0) < 1500) break;
        socket.serializeAttachment({...member, lastWaveAt: now});
        const targetId = typeof data.targetId === "string" ? data.targetId : null;
        const payload = {
          t: "pet_wave",
          fromId: member.id,
          fromName: member.name,
          petName: member.pet?.name ?? "Pet",
          targetId
        };
        if (targetId) {
          for (const peer of this.state.getWebSockets()) {
            const pm = peer.deserializeAttachment();
            if (pm && (pm.id === targetId || peer === socket)) {
              if (peer !== socket) this.send(peer, payload);
            }
          }
        } else {
          this.broadcast(payload, socket);
        }
        break;
      }
      case "end":
        if (member.host) {
          this.room = undefined;
          this.messages = [];
          this.broadcast({t: "ended"});
          for (const peer of this.state.getWebSockets()) {
            peer.serializeAttachment(null);
            peer.close(1000, "Studio ended");
          }
          await Promise.all([this.state.storage.deleteAlarm(), this.state.storage.deleteAll()]);
        }
    }
  }

  async recordPlayback(data) {
    if (Array.isArray(data.queue)) {
      this.playbackQueue = data.queue;
      this.playbackHash = data.qh;
    }
    if (data.playing !== true) return;
    const queued = data.qh === this.playbackHash && Number.isInteger(data.index)
      ? this.playbackQueue[data.index] : null;
    const tracks = appendStudioTrack(this.played.tracks, sessionTrack(data.current) ?? sessionTrack(queued));
    if (tracks === this.played.tracks) return;
    this.played = {tracks, revision: this.played.revision + 1};
    await this.state.storage.put("played", this.played);
  }

  async addMessage(socket, member, data, now) {
    const {kind, clientId} = data;
    if (typeof clientId !== "string" || !/^[a-f0-9-]{36}$/.test(clientId)) return;
    const value = typeof data.value === "string" ? data.value.trim() : "";
    if ((kind !== "text" || !value || value.length > 240) &&
        (kind !== "sticker" || !stickers.has(value))) {
      this.send(socket, {t: "chat_error", clientId, message: "This message couldn't be sent."});
      return;
    }
    if (now - member.lastChatAt < 350) {
      this.send(socket, {t: "chat_error", clientId, message: "Slow down a little and try again."});
      return;
    }
    socket.serializeAttachment({...member, lastChatAt: now});
    const window = this.chatWindow(now);
    const message = {
      id: crypto.randomUUID(), clientId, sender: member.id, name: member.name, kind, value, at: now
    };
    this.messages = [...this.messages.filter(item => item.at >= window.startsAt), message].slice(-maxHistory);
    // Queue both writes before yielding, so a later event can't persist an older snapshot.
    await Promise.all([
      this.state.storage.put("chat", this.messages),
      this.state.storage.setAlarm(window.resetsAt)
    ]);
    this.broadcast({t: "chat_message", ...window, s: now, message});
    const session = this.room?.privateSession;
    const recipient = session?.members.find(account => account !== member.account);
    if (this.spaces && session && recipient && shouldAlertChat(this.state.getWebSockets(), recipient, Date.now())) {
      const space = this.spaces.get(this.spaces.idFromName("private-spaces"));
      this.state.waitUntil(space.fetch(new Request("https://space.internal/_notify-private", {
        method: "POST",
        body: JSON.stringify({sender: member.account, recipient, session: session.session})
      })).catch(() => {}));
    }
  }

  async alarm() {
    if (!this.room) return;
    const now = Date.now();
    const snapshot = this.chatSnapshot(now);
    this.messages = snapshot.messages;
    this.broadcast(snapshot);
    if (snapshot.messages.length === 0) await this.state.storage.delete("chat");
    else await this.state.storage.setAlarm(snapshot.resetsAt);
  }

  webSocketClose(socket) {
    const member = socket.deserializeAttachment();
    socket.serializeAttachment(null);
    if (!member) return;
    this.broadcast({t: "members", list: this.members()}, socket);
    if (member.host) this.broadcast({t: "host_away"}, socket);
  }

  webSocketError(socket) {
    this.webSocketClose(socket);
    socket.close(1011, "Studio connection error");
  }
}
