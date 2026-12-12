import assert from "node:assert/strict";
import {test} from "node:test";
import worker, {PrivateSpaces, StudioRoom} from "./relay.mjs";
import {accountId} from "./private-spaces.mjs";

const root = "https://studio.example";
const owner = "a".repeat(64);
const partner = "b".repeat(64);
const other = "c".repeat(64);

function request(path, key, input, headers = {}) {
  return new Request(root + path, {
    method: input === undefined ? "GET" : "POST",
    headers: {...(key ? {Authorization: "Bearer " + key} : {}), ...headers},
    body: input === undefined ? undefined : JSON.stringify(input)
  });
}

function state() {
  const entries = new Map();
  const sockets = [];
  let pending = Promise.resolve();
  const serial = action => {
    const next = pending.then(action);
    pending = next.catch(() => {});
    return next;
  };
  const storage = {
    async get(key) { return structuredClone(entries.get(key)); },
    async put(key, value) { entries.set(key, structuredClone(value)); },
    async delete(key) { entries.delete(key); },
    async deleteAlarm() {},
    async deleteAll() { entries.clear(); },
    transaction: action => serial(() => action(storage))
  };
  return {
    storage,
    sockets,
    waitUntil(promise) { promise.catch(() => {}); },
    blockConcurrencyWhile: serial,
    getWebSockets: () => sockets,
    acceptWebSocket(socket) { sockets.push(socket); },
    ready: () => pending
  };
}

function environment() {
  const rooms = new Map();
  const env = {
    ROOMS: {
      idFromName: code => code,
      get(code) {
        if (!rooms.has(code)) {
          const ctx = state();
          const room = new StudioRoom(ctx);
          rooms.set(code, {room, ctx, fetch: async request => {
            await ctx.ready();
            return room.fetch(request);
          }});
        }
        return rooms.get(code);
      }
    }
  };
  const spaces = new PrivateSpaces(state(), env);
  env.SPACES = {idFromName: id => id, get: () => spaces};
  return env;
}

const call = (env, ...args) => worker.fetch(request(...args), env);

async function createPair(env) {
  const response = await call(env, "/space/create", owner, {name: "Our space"});
  assert.equal(response.status, 200);
  const {space} = await (await call(env, "/space/invite", owner, {})).json();
  const joined = await call(env, "/space/join", partner, {code: space.invite});
  assert.equal(joined.status, 200);
  return space.invite;
}

test("only the two paired keys can see the space and an invite is used once", async () => {
  const env = environment();
  const invite = await createPair(env);
  assert.equal((await call(env, "/space/join", other, {code: invite})).status, 404);
  assert.equal((await call(env, "/space/create", partner, {name: "Another"})).status, 409);
  assert.equal((await call(env, "/space/invite", partner, {})).status, 403);
  assert.equal((await call(env, "/space/invite", owner, {})).status, 409);
  assert.deepEqual(await (await call(env, "/space", other)).json(), {space: null});
  assert.deepEqual(await (await call(env, "/space", partner)).json(), {
    space: {name: "Our space", isOwner: false, hasPartner: true, invite: null}
  });
  assert.equal((await call(env, "/space", null, undefined, {
    "X-Label-Account": await accountId(request("/space", owner))
  })).status, 401);
});

test("a replaced or expired invitation cannot be redeemed", async t => {
  let now = 1_800_000_000_000;
  t.mock.method(Date, "now", () => now);
  const env = environment();
  await call(env, "/space/create", owner, {name: "Our space"});
  const old = (await (await call(env, "/space/invite", owner, {})).json()).space.invite;
  const next = (await (await call(env, "/space/invite", owner, {})).json()).space.invite;
  assert.equal((await call(env, "/space/join", other, {code: old})).status, 404);
  now += 86_400_000;
  assert.equal((await call(env, "/space/join", partner, {code: next})).status, 404);
  const fresh = (await (await call(env, "/space/invite", owner, {})).json()).space.invite;
  const claims = await Promise.all([partner, other].map(key =>
    call(env, "/space/join", key, {code: fresh})
  ));
  assert.deepEqual(claims.map(response => response.status).sort(), [200, 404]);
});

test("both partners resolve to one session, while outsiders and spoofed headers are rejected", async t => {
  const env = environment();
  await createPair(env);
  const sessions = await Promise.all([partner, owner].map(async key =>
    (await call(env, "/space/listen", key, {})).json()
  ));
  const code = sessions[0].code;
  assert.equal(sessions[1].code, code);
  assert.equal(sessions.filter(session => session.isHost).length, 1);
  assert.equal((await call(env, "/space/listen", other, {})).status, 409);
  const upgrade = {Upgrade: "websocket"};
  for (const key of [undefined, other]) {
    const denied = await call(env, "/ws/" + code, key, undefined, {
      ...upgrade, "X-Label-Account": await accountId(request("/space", owner))
    });
    assert.equal(denied.status, 403);
  }

  class Socket {
    readyState = 1;
    sent = [];
    serializeAttachment(value) { this.attachment = value; }
    deserializeAttachment() { return this.attachment; }
    send(value) { this.sent.push(JSON.parse(value)); }
    close() { this.readyState = 3; }
  }
  const nativeResponse = globalThis.Response;
  t.mock.method(globalThis, "Response", function (body, options) {
    if (options?.status === 101) return {status: 101, webSocket: options.webSocket};
    return new nativeResponse(body, options);
  });
  Response.json = nativeResponse.json;
  globalThis.WebSocketPair = class {};
  t.mock.method(globalThis, "WebSocketPair", function () {
    return [new Socket(), new Socket()];
  });

  assert.equal((await call(env, "/ws/" + code, partner, undefined, upgrade)).status, 101);
  assert.equal((await call(env, "/ws/" + code, owner, undefined, upgrade)).status, 101);
  const {ctx, room} = env.ROOMS.get(code);
  assert.equal(ctx.sockets.length, 2);
  assert.equal(ctx.sockets.filter(socket => socket.attachment.host).length, 1);
  assert.equal(ctx.sockets[0].attachment.host, sessions[0].isHost);
  const host = ctx.sockets.find(socket => socket.attachment.host);
  await room.webSocketMessage(host, JSON.stringify({t: "end"}));
  assert.equal(ctx.sockets.every(socket => socket.readyState === 3), true);
  const newSession = await (await call(env, "/space/listen", owner, {})).json();
  assert.equal(newSession.isHost, true);
  assert.equal(typeof newSession.code, "string");
  // The old room is gone unless the random code was reused by the same space.
  assert.equal((await (await call(env, "/space", owner)).json()).space.name, "Our space");
});

const jpeg = new Uint8Array([255, 216, 255, 224, 10, 255, 217]);
const m4a = Uint8Array.from([0, 0, 0, 24, 102, 116, 121, 112, 77, 52, 65, 32]);

function upload(env, key, kind, data, title = "") {
  const path = root + "/space/media/" + kind + "?title=" + encodeURIComponent(title);
  return worker.fetch(new Request(path, {
    method: "POST",
    headers: {
      Authorization: "Bearer " + key,
      "Content-Type": kind === "photo" ? "image/jpeg" : "audio/mp4"
    },
    body: data
  }), env);
}

test("space members can share media privately and remove it for both people", async () => {
  const env = environment();
  await createPair(env);
  const photo = await upload(env, owner, "photo", jpeg);
  assert.equal(photo.status, 201);
  const photos = await photo.json();
  assert.equal(photos.cover, photos.photos[0].id);

  const voice = await upload(env, partner, "voice", m4a, "Our take");
  assert.equal(voice.status, 201);
  const {voices} = await voice.json();
  const path = "/space/media/file/" + voices[0].id;
  assert.equal(voices[0].title, "Our take");
  assert.equal((await call(env, "/space/media", other)).status, 403);
  assert.equal((await call(env, path, other)).status, 403);

  await call(env, "/space/create", other, {name: "Other space"});
  assert.equal((await call(env, path, other)).status, 404);
  const download = await call(env, path, owner);
  assert.equal(download.headers.get("Content-Type"), "audio/mp4");
  assert.equal(download.headers.get("Cache-Control"), "no-store");
  assert.deepEqual(new Uint8Array(await download.arrayBuffer()), m4a);

  const deleteRequest = new Request(root + path, {
    method: "DELETE",
    headers: {Authorization: "Bearer " + owner}
  });
  assert.equal((await worker.fetch(deleteRequest, env)).status, 200);
  assert.equal((await call(env, path, partner)).status, 404);
});

test("upload sizes, formats and shared quotas are enforced", async () => {
  const env = environment();
  await createPair(env);
  assert.equal((await upload(env, owner, "photo", new Uint8Array(1024 * 1024 + 1))).status, 413);
  assert.equal((await upload(env, owner, "photo", m4a)).status, 415);

  const uploads = await Promise.all(Array.from({length: 8}, (_, i) =>
    upload(env, i % 2 ? owner : partner, "photo", jpeg)
  ));
  assert.equal(uploads.filter(response => response.status === 201).length, 7);
  assert.equal(uploads.filter(response => response.status === 409).length, 1);
  for (let i = 0; i < 5; i++) assert.equal((await upload(env, partner, "voice", m4a)).status, 201);
  assert.equal((await upload(env, owner, "voice", m4a)).status, 409);
});

test("photo order and cover are shared and stale orders are rejected", async () => {
  const env = environment();
  await createPair(env);
  await upload(env, owner, "photo", jpeg);
  const {photos} = await (await upload(env, partner, "photo", jpeg)).json();
  const ids = photos.map(photo => photo.id).reverse();
  const arrange = values => worker.fetch(new Request(root + "/space/media/photo-order", {
    method: "PUT",
    headers: {Authorization: "Bearer " + partner},
    body: JSON.stringify(values)
  }), env);
  assert.equal((await arrange({ids: ids.slice(1)})).status, 409);
  assert.equal((await arrange({ids, cover: ids[0]})).status, 200);
  const media = await (await call(env, "/space/media", owner)).json();
  assert.deepEqual(media.photos.map(photo => photo.id), ids);
  assert.equal(media.cover, ids[0]);
});

test("Our Mixtape is shared by a pair and survives ending a Studio", async () => {
  const env = environment();
  const path = "/space/mixtape";
  await call(env, "/space/create", owner, {name: "Our space"});
  assert.equal((await call(env, path, owner)).status, 403);
  const {space} = await (await call(env, "/space/invite", owner, {})).json();
  await call(env, "/space/join", partner, {code: space.invite});

  const song = {videoId: "abcdefghijk", title: "First song", artist: "An artist", note: "For our drive"};
  const saved = await call(env, path, owner, song);
  assert.equal(saved.status, 200);
  assert.equal(saved.headers.get("Cache-Control"), "no-store");
  const {tracks: [track]} = await saved.json();
  assert.deepEqual(track, {id: track.id, ...song});
  assert.deepEqual(await (await call(env, path, partner)).json(), {tracks: [track]});
  assert.equal((await call(env, path, other)).status, 403);
  assert.equal((await call(env, path, null)).status, 401);

  const fourth = "d".repeat(64);
  await call(env, "/space/create", other, {name: "Other space"});
  const otherSpace = (await (await call(env, "/space/invite", other, {})).json()).space;
  await call(env, "/space/join", fourth, {code: otherSpace.invite});
  assert.deepEqual(await (await call(env, path, other)).json(), {tracks: []});
  const remove = key => worker.fetch(new Request(root + path + "/" + track.id, {
    method: "DELETE",
    headers: {Authorization: "Bearer " + key}
  }), env);
  assert.deepEqual(await (await remove(other)).json(), {tracks: []});
  assert.deepEqual(await (await call(env, path, partner)).json(), {tracks: [track]});

  const {code} = await (await call(env, "/space/listen", owner, {})).json();
  const {room} = env.ROOMS.get(code);
  await room.webSocketMessage({deserializeAttachment: () => ({host: true})}, '{"t":"end"}');
  assert.equal(room.room, undefined);
  assert.deepEqual(await (await call(env, path, partner)).json(), {tracks: [track]});

  assert.deepEqual(await (await remove(partner)).json(), {tracks: []});
  const {tracks: [replacement]} = await (await call(env, path, owner, song)).json();
  assert.notEqual(replacement.id, track.id);
  assert.deepEqual(await (await remove(partner)).json(), {tracks: [replacement]});
});

test("Our Mixtape validates input and serializes duplicate adds and capacity", async () => {
  const env = environment();
  await createPair(env);
  const path = "/space/mixtape";
  const song = {videoId: "abcdefghijk", title: "Song", artist: "Artist", note: "Our song"};
  for (const changes of [
    {videoId: "https://example.com/"},
    {title: "   "},
    {note: "a".repeat(161)},
    {note: "a".repeat(8192)}
  ]) {
    assert.equal((await call(env, path, owner, {...song, ...changes})).status, 400);
  }

  const responses = await Promise.all([
    call(env, path, owner, song),
    call(env, path, partner, {...song, note: "Another note"})
  ]);
  const [first, second] = await Promise.all(responses.map(response => response.json()));
  assert.equal(first.tracks.length, 1);
  assert.deepEqual(first, second);

  const additions = await Promise.all(Array.from({length: 50}, (_, index) =>
    call(env, path, index % 2 ? owner : partner, {
      ...song, videoId: String(index).padStart(11, "0")
    })
  ));
  assert.equal(additions.filter(response => response.status === 409).length, 1);
  const {tracks} = await (await call(env, path, owner)).json();
  assert.equal(tracks.length, 50);
  assert.equal((await call(env, path, partner, song)).status, 200);
});

const pairSong = {videoId: "AbCdEfGhI_1", title: "First song", artist: "An artist"};
const nextPairSong = {...pairSong, videoId: "AbCdEfGhI_2", title: "Second song"};

test("DJ picks alternate, reject stale resets and are private to the pair", async () => {
  const env = environment();
  await createPair(env);
  const path = "/space/pair/dj";
  assert.equal((await call(env, path, other)).status, 403);
  const added = await Promise.all([call(env, path, owner, pairSong), call(env, path, owner, nextPairSong)]);
  assert.deepEqual(added.map(result => result.status).sort(), [200, 409]);
  const initial = await (await call(env, path, partner)).json();
  assert.equal(initial.yourTurn, true);
  const alternate = initial.tracks[0].videoId === pairSong.videoId ? nextPairSong : pairSong;
  assert.equal((await call(env, path, partner, alternate)).status, 200);
  assert.equal((await call(env, path, owner, {reset: true, lastId: initial.tracks[0].id})).status, 409);
  const updated = await (await call(env, path, owner)).json();
  assert.deepEqual(updated.tracks.map(pick => pick.by), ["owner", "partner"]);
  const reset = await call(env, path, owner, {reset: true, lastId: updated.tracks[1].id});
  assert.deepEqual(await reset.json(), {tracks: [], yourTurn: true});
});

test("weekly blend only reveals artists when both users opt in, and expires each week", async t => {
  let now = Date.UTC(2026, 11, 6, 23, 59);
  t.mock.method(Date, "now", () => now);
  const env = environment();
  await createPair(env);
  const path = "/space/pair/blend";
  await call(env, path, owner, {artists: ["First artist"]});
  assert.deepEqual(await (await call(env, path, partner)).json(), {mine: [], partner: []});
  assert.deepEqual(await (await call(env, path, partner, {artists: ["Second artist"]})).json(), {
    mine: ["Second artist"], partner: ["First artist"]
  });
  await call(env, path, owner, {artists: []});
  assert.deepEqual(await (await call(env, path, partner)).json(), {mine: ["Second artist"], partner: []});
  assert.equal((await call(env, path, owner, {artists: [42]})).status, 400);
  now += 120_000;
  assert.deepEqual(await (await call(env, path, partner)).json(), {mine: [], partner: []});
});

test("duet replies reference the same song and only the recording owner can delete the audio", async () => {
  const env = environment();
  await createPair(env);
  const path = "/space/pair/duet";
  const bytes = new Uint8Array([0, 0, 0, 24, 102, 116, 121, 112, 1, 2, 3, 4]);
  const upload = (key, song = pairSong, replyTo) => {
    const query = new URLSearchParams({...song, cueMs: "9200", name: "Vocal"});
    if (replyTo) query.set("replyTo", replyTo);
    return worker.fetch(new Request(root + path + "?" + query, {
      method: "POST",
      headers: {Authorization: "Bearer " + key, "Content-Type": "audio/mp4"},
      body: bytes
    }), env);
  };
  const deleteTake = (key, id) => worker.fetch(new Request(root + path + "/" + id, {
    method: "DELETE", headers: {Authorization: "Bearer " + key}
  }), env);
  assert.equal((await upload(other)).status, 403);
  const original = (await (await upload(owner)).json()).takes[0];
  assert.equal(original.cueMs, 9200);
  assert.equal(original.mine, true);
  assert.equal((await upload(owner, pairSong, original.id)).status, 409);
  assert.equal((await upload(partner, nextPairSong, original.id)).status, 409);
  const reply = (await (await upload(partner, pairSong, original.id)).json()).takes[1];
  assert.equal(reply.replyTo, original.id);
  assert.equal((await upload(partner, pairSong, original.id)).status, 409);
  assert.equal((await call(env, path + "/" + original.id, other)).status, 403);
  const audio = await call(env, path + "/" + original.id, partner);
  assert.deepEqual(new Uint8Array(await audio.arrayBuffer()), bytes);
  assert.equal((await deleteTake(partner, original.id)).status, 403);
  const removed = await deleteTake(owner, original.id);
  assert.deepEqual((await removed.json()).takes.map(take => [take.id, take.replyTo]), [[reply.id, null]]);
  assert.equal((await call(env, path + "/" + original.id, partner)).status, 404);
});

test("saved sessions use host playback order, are shared with the pair, and outlive the room", async () => {
  const env = environment();
  await createPair(env);
  const {code} = await (await call(env, "/space/listen", owner, {})).json();
  const {room, ctx} = env.ROOMS.get(code);
  const socket = host => ({
    readyState: 1,
    attachment: {host},
    deserializeAttachment() { return this.attachment; },
    serializeAttachment(profile) { this.attachment = profile; },
    send() {},
    close() { this.readyState = 3; }
  });
  const host = socket(true);
  const guest = socket(false);
  ctx.sockets.push(host, guest);
  const post = (sender, payload) => room.webSocketMessage(sender, JSON.stringify(payload));
  const song = (video, title) => ({id: "https://music.youtube.com/watch?v=" + video, title, artist: "Band"});
  const a = song("OZRYzH0Q0pU", "First");
  const b = song("ZAn3JdtSrnY", "Second");
  const unplayed = song("RnatkV_92Bw", "Never played");
  const path = "/space/sessions";
  assert.equal((await call(env, path, owner, {code, title: "Empty room"})).status, 409);
  assert.equal((await call(env, path, other)).status, 403);
  assert.equal((await call(env, "/played?session=spoof", partner)).status, 404);
  await post(guest, {t: "state", playing: true, current: unplayed});
  await post(host, {t: "state", playing: true, index: 0, qh: 1, queue: [a, b, unplayed]});
  await post(host, {t: "beat", playing: true, index: 0, qh: 1});
  await post(host, {t: "beat", playing: false, index: 2, qh: 1});
  await post(host, {t: "beat", playing: true, index: 1, qh: 1});
  await post(host, {t: "beat", playing: true, qh: 2, current: a});
  assert.equal((await call(env, path, owner, {code: "WRONG", title: "Wrong room"})).status, 409);
  const first = await (await call(env, path, partner, {code, title: "Night mix", note: "In order"})).json();
  assert.deepEqual(first.session.tracks.map(track => track.title), ["First", "Second", "First"]);
  assert.equal(first.session.tracks[0].id, "https://www.youtube.com/watch?v=OZRYzH0Q0pU");
  await call(env, path, owner, {code, title: "New title"});
  await post(host, {t: "end"});
  const result = await (await call(env, path, owner)).json();
  assert.equal(result.sessions.length, 1);
  assert.equal(result.sessions[0].id, first.session.id);
  assert.equal(result.sessions[0].title, "New title");
  assert.equal(result.sessions[0].tracks.length, 3);

  const remove = key => worker.fetch(new Request(root + path + "/" + first.session.id, {
    method: "DELETE", headers: {Authorization: "Bearer " + key}
  }), env);
  assert.equal((await remove(other)).status, 403);
  assert.deepEqual(await (await remove(partner)).json(), {sessions: []});
});
