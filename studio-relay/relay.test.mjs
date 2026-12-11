import assert from "node:assert/strict";
import {test} from "node:test";
import worker, {StudioRoom} from "./relay.mjs";

const day = 86_400_000;

function connection(id, host = false) {
  return {
    attachment: {id, name: id, host, lastChatAt: 0},
    received: [],
    readyState: 1,
    deserializeAttachment() { return this.attachment; },
    serializeAttachment(profile) { this.attachment = profile; },
    send(data) { this.received.push(JSON.parse(data)); },
    close() { this.readyState = 3; }
  };
}

async function studio() {
  const values = new Map();
  const sockets = [];
  let ready;
  const state = {
    storage: {
      async get(key) { return values.get(key); },
      async put(key, value) { values.set(key, structuredClone(value)); },
      async delete(key) { values.delete(key); },
      async deleteAll() { values.clear(); },
      async setAlarm(time) { this.nextAlarm = time; },
      async deleteAlarm() { this.nextAlarm = null; }
    },
    blockConcurrencyWhile(load) { ready = load(); },
    getWebSockets() { return sockets; }
  };
  const room = new StudioRoom(state);
  await ready;
  const response = await room.fetch(new Request("https://studio.internal/create", {method: "POST"}));
  assert.equal(response.status, 200);
  const host = connection("Host", true);
  const guest = connection("Guest");
  sockets.push(host, guest);
  return {room, state, sockets, values, host, guest, ready: () => ready};
}

async function send(room, socket, data) {
  await room.webSocketMessage(socket, JSON.stringify(data));
}

test("chat echoes to both members and is restored from storage on a late join", async () => {
  const {room, state, sockets, values, host, guest, ready} = await studio();
  const clientId = crypto.randomUUID();
  await send(room, host, {t: "chat_send", kind: "text", value: " Hi 🎶 ", clientId, sender: "fake"});
  const event = guest.received.at(-1);
  assert.equal(event.t, "chat_message");
  assert.deepEqual(host.received.at(-1), event);
  assert.equal(event.message.sender, "Host");
  assert.equal(event.message.clientId, clientId);
  assert.equal(event.message.value, "Hi 🎶");
  assert.equal(state.storage.nextAlarm, event.resetsAt);
  await send(room, guest, {t: "chat_send", kind: "sticker", value: "love", clientId: crypto.randomUUID()});
  assert.equal(host.received.at(-1).message.kind, "sticker");
  assert.equal(values.get("chat").length, 2);

  const rehydrated = new StudioRoom(state);
  await ready();
  const late = connection("Late");
  sockets.push(late);
  await send(rehydrated, late, {t: "chat_sync"});
  assert.deepEqual(late.received.at(-1).messages.map(message => message.value), ["Hi 🎶", "love"]);
});

test("expired chat cannot be read while the cleanup alarm is pending", async t => {
  let now = 1_800_000_000_000;
  t.mock.method(Date, "now", () => now);
  const {room, values, host, guest} = await studio();
  await send(room, host, {t: "chat_send", kind: "text", value: "before", clientId: crypto.randomUUID()});
  now += day - 1;
  await send(room, guest, {t: "chat_sync"});
  assert.equal(guest.received.at(-1).messages.length, 1);

  now++;
  await send(room, guest, {t: "chat_sync"});
  assert.deepEqual(guest.received.at(-1).messages, []);
  assert.equal(guest.received.at(-1).resetsAt, now + day);
  assert.equal(values.get("chat").length, 1);

  await room.alarm();
  assert.equal(values.has("chat"), false);
  assert.deepEqual(host.received.at(-1).messages, []);
  await send(room, guest, {t: "chat_send", kind: "text", value: "after", clientId: crypto.randomUUID()});
  assert.deepEqual(values.get("chat").map(message => message.value), ["after"]);
});

test("chat rejects invalid stickers and guests cannot publish host playback state", async () => {
  const {room, host, guest} = await studio();
  await send(room, guest, {t: "chat_send", kind: "sticker", value: "unknown", clientId: crypto.randomUUID()});
  assert.equal(guest.received.at(-1).t, "chat_error");
  await send(room, guest, {t: "state", index: 5});
  assert.equal(host.received.length, 0);
  await send(room, host, {t: "state", index: 2, pos: 1200});
  assert.equal(guest.received.at(-1).index, 2);
  await send(room, guest, {t: "need_state"});
  assert.equal(host.received.at(-1).t, "need_state");
});

test("host can end a room and delete its chat and scheduled reset", async () => {
  const {room, host, guest, state, values} = await studio();
  await send(room, guest, {t: "chat_send", kind: "text", value: "today", clientId: crypto.randomUUID()});
  await send(room, guest, {t: "end"});
  assert.equal(host.readyState, 1);
  await send(room, host, {t: "end"});
  assert.equal(guest.received.at(-1).t, "ended");
  assert.equal(guest.readyState, 3);
  assert.equal(values.size, 0);
  assert.equal(state.storage.nextAlarm, null);
});

test("the relay advertises chat and generates codes that it can route", async () => {
  const seen = [];
  const env = {
    STUDIO_KEY: "test",
    ROOMS: {
      idFromName(code) { return code; },
      get(code) {
        seen.push(code);
        return {fetch: async () => Response.json({hostToken: "test-host"})};
      }
    }
  };
  const headers = {"X-Studio-Key": "test"};
  const base = "https://studio.example";
  const unauthorized = await worker.fetch(new Request(base + "/health"), env);
  assert.equal(unauthorized.status, 401);
  const health = await worker.fetch(new Request(base + "/health", {headers}), env);
  const supported = await health.json();
  assert.equal(supported.chat, true);
  assert.equal(supported.privateSpaces, true);
  assert.equal(supported.spaceMedia, true);
  assert.equal(supported.spaceMixtape, true);
  const created = await worker.fetch(new Request(base + "/create", {method: "POST", headers}), env);
  const {code} = await created.json();
  assert.match(code, /^[A-HJ-KM-NP-Z2-9]{6}$/);
  const routed = await worker.fetch(new Request(base + "/ws/" + code, {headers}), env);
  assert.equal(routed.status, 200);
  assert.deepEqual(seen, [code, code]);
});
