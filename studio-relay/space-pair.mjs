import {readBoundedBody} from "./request-body.mjs";

const headers = {"Cache-Control": "no-store"};
const json = (value, status = 200) => Response.json(value, {status, headers});
const error = (status, message) => json({error: message}, status);
const weekMs = 7 * 24 * 60 * 60 * 1000;
const maxAudio = 1024 * 1024;

function track(input) {
  const videoId = input?.videoId;
  const title = typeof input?.title === "string" ? input.title.trim().slice(0, 200) : "";
  const artist = typeof input?.artist === "string" ? input.artist.trim().slice(0, 200) : "";
  return typeof videoId === "string" && /^[a-zA-Z0-9_-]{11}$/.test(videoId) && title
    ? {videoId, title, artist}
    : null;
}

async function inputJson(request) {
  try {
    const body = await readBoundedBody(request, 8192);
    return body ? JSON.parse(new TextDecoder().decode(body)) : null;
  } catch {
    return null;
  }
}

export async function spacePair(request, storage, space, user) {
  const url = new URL(request.url);
  const action = url.pathname.slice("/space/pair/".length);
  const role = space.owner === user ? "owner" : "partner";
  if (action === "dj") return dj(request, storage, space.id, role);
  if (action === "blend") return blend(request, storage, space.id, role);
  if (action === "duet" || action.startsWith("duet/")) {
    return duet(request, storage, space.id, role, action, url);
  }
  return error(404, "Private Space action not found.");
}

async function dj(request, storage, spaceId, role) {
  const key = "pair-dj:" + spaceId;
  const view = picks => json({tracks: picks, yourTurn: picks.at(-1)?.by !== role});
  if (request.method === "GET") return view(await storage.get(key) ?? []);
  if (request.method !== "POST") return error(405, "Unsupported DJ action.");
  const input = await inputJson(request);
  return storage.transaction(async tx => {
    const picks = await tx.get(key) ?? [];
    if (input?.reset === true) {
      if (picks.at(-1)?.id !== input.lastId) return error(409, "DJ picks changed. Refresh first.");
      await tx.delete(key);
      return view([]);
    }
    const song = track(input);
    if (!song) return error(400, "Choose a YouTube song first.");
    if (picks.some(pick => pick.videoId === song.videoId && pick.by === role)) return view(picks);
    if (picks.at(-1)?.by === role) return error(409, "It's your partner's turn.");
    if (picks.some(pick => pick.videoId === song.videoId)) return error(409, "That song is already in your set.");
    if (picks.length >= 24) return error(409, "This set is full. Start a new set.");
    const updated = [...picks, {id: crypto.randomUUID(), ...song, note: "", by: role}];
    await tx.put(key, updated);
    return view(updated);
  });
}

async function blend(request, storage, spaceId, role) {
  const key = "pair-blend:" + spaceId;
  // Monday 00:00 UTC marks the start of each weekly blend.
  const week = Math.floor((Date.now() + 3 * 86400000) / weekMs);
  const load = async tx => {
    const previous = await tx.get(key);
    return previous?.week === week ? previous : {week};
  };
  const view = value => {
    const other = role === "owner" ? "partner" : "owner";
    return json({mine: value[role] ?? [], partner: value[role]?.length ? value[other] ?? [] : []});
  };
  if (request.method === "GET") return view(await load(storage));
  if (request.method !== "POST") return error(405, "Unsupported blend action.");
  const input = await inputJson(request);
  if (!Array.isArray(input?.artists) || input.artists.length > 3 ||
      input.artists.some(name => typeof name !== "string" || !name.trim() || name.length > 100)) {
    return error(400, "Choose up to three artists.");
  }
  return storage.transaction(async tx => {
    const shared = await load(tx);
    shared[role] = [...new Set(input.artists.map(name => name.trim()))];
    await tx.put(key, shared);
    return view(shared);
  });
}

async function duet(request, storage, spaceId, role, action, url) {
  const key = "pair-duet:" + spaceId;
  const audioKey = id => "pair-audio:" + spaceId + ":" + id;
  const view = takes => json({takes: takes.map(({by, ...take}) => ({...take, mine: by === role}))});
  if (action === "duet" && request.method === "GET") return view(await storage.get(key) ?? []);
  if (action === "duet" && request.method === "POST") {
    if (request.headers.get("Content-Type") !== "audio/mp4") return error(415, "Choose an M4A recording.");
    const song = track(Object.fromEntries(url.searchParams));
    const cue = url.searchParams.get("cueMs");
    const cueMs = Number(cue);
    const replyTo = url.searchParams.get("replyTo");
    const title = (url.searchParams.get("name") ?? "").trim().slice(0, 60);
    if (!song || !cue || !Number.isSafeInteger(cueMs) || cueMs < 0 || cueMs > 86_400_000) {
      return error(400, "Choose a song and a valid recording position.");
    }
    const bytes = await readBoundedBody(request, maxAudio).catch(() => null);
    if (!bytes) return error(413, "Choose a recording smaller than 1 MiB.");
    if (bytes.length < 12 || String.fromCharCode(...bytes.subarray(4, 8)) !== "ftyp") {
      return error(415, "This recording isn't an M4A file.");
    }
    return storage.transaction(async tx => {
      const takes = await tx.get(key) ?? [];
      if (takes.length >= 8) return error(409, "Remove an old take before adding another.");
      const original = replyTo && takes.find(take => take.id === replyTo && !take.replyTo);
      if (replyTo && (!original || original.by === role || original.videoId !== song.videoId ||
          takes.some(take => take.replyTo === replyTo))) {
        return error(409, "That take is no longer available for a reply.");
      }
      const id = crypto.randomUUID();
      const updated = [...takes, {id, ...song, name: title || "Vocal take", cueMs, replyTo, by: role}];
      await tx.put(audioKey(id), bytes);
      await tx.put(key, updated);
      return view(updated);
    });
  }

  const id = /^duet\/([a-f0-9-]{36})$/.exec(action)?.[1];
  if (!id || !["GET", "DELETE"].includes(request.method)) return error(404, "Duet action not found.");
  return storage.transaction(async tx => {
    const takes = await tx.get(key) ?? [];
    const take = takes.find(item => item.id === id);
    if (!take) return error(404, "This take was removed.");
    if (request.method === "GET") {
      const bytes = await tx.get(audioKey(id));
      if (!bytes) return error(404, "This audio was removed.");
      return new Response(bytes, {headers: {...headers, "Content-Type": "audio/mp4", "X-Content-Type-Options": "nosniff"}});
    }
    if (take.by !== role) return error(403, "Only the person who recorded this take can remove it.");
    await tx.delete(audioKey(id));
    const remaining = takes.filter(item => item.id !== id)
      .map(item => item.replyTo === id ? {...item, replyTo: null} : item);
    await tx.put(key, remaining);
    return view(remaining);
  });
}
