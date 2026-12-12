import {readBoundedBody} from "./request-body.mjs";

const route = "/space/sessions";
const sessionIdPattern = /^[a-f0-9-]{36}$/;
const sessionLimit = 20;
const playbackLimit = 60;
const headers = {"Cache-Control": "no-store"};
const json = data => Response.json(data, {headers});
const error = (status, message) => Response.json({error: message}, {status, headers});

export function sessionTrack(song) {
  if (typeof song?.id !== "string" || typeof song?.title !== "string") return null;
  let url;
  try { url = new URL(song.id); } catch { return null; }
  if (url.protocol !== "https:" || url.username || url.password) return null;
  const videoId = url.hostname === "youtu.be" ? url.pathname.slice(1) :
    ["www.youtube.com", "music.youtube.com", "youtube.com"].includes(url.hostname) && url.pathname === "/watch"
      ? url.searchParams.get("v") : null;
  const title = song.title.trim().slice(0, 160);
  if (!/^[a-zA-Z0-9_-]{11}$/.test(videoId ?? "") || !title) return null;
  return {
    id: "https://www.youtube.com/watch?v=" + videoId,
    title,
    artist: typeof song.artist === "string" ? song.artist.trim().slice(0, 120) : "",
    thumbnailUrl: "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg"
  };
}

export function appendStudioTrack(played, song) {
  return !song || played.at(-1)?.id === song.id ? played : [...played, song].slice(-playbackLimit);
}

export async function savedSessions(request, path, storage, space, rooms) {
  if (!space?.partner) return error(403, "Pair with your partner before saving sessions.");
  const key = "saved-sessions:" + space.id;
  if (path === route && request.method === "GET") {
    return json({sessions: await storage.get(key) ?? []});
  }
  if (path === route && request.method === "POST") {
    const body = await readBoundedBody(request, 4096).catch(() => null);
    if (!body) return error(400, "Provide a name for this session.");
    let draft;
    try { draft = JSON.parse(new TextDecoder().decode(body)); } catch {
      return error(400, "Invalid session details.");
    }
    const title = typeof draft?.title === "string" ? draft.title.trim() : "";
    const note = typeof draft?.note === "string" ? draft.note.trim() : "";
    if (!title || title.length > 60 || note.length > 240) return error(400, "Use a name of 1 to 60 characters and a note up to 240.");
    const active = space.session;
    if (!active || draft?.code !== active.code) return error(409, "Open the private Studio you want to save.");
    const room = rooms.get(rooms.idFromName(active.code));
    const response = await room.fetch(new Request("https://studio.internal/played?session=" + active.id));
    if (!response.ok) return error(409, "This Studio has ended or the relay needs an update.");
    const snapshot = await response.json();
    const tracks = Array.isArray(snapshot.tracks) ? snapshot.tracks.map(sessionTrack).filter(Boolean).slice(-playbackLimit) : [];
    if (!tracks.length) return error(409, "Play a song in your private Studio before saving.");
    return storage.transaction(async tx => {
      const entries = await tx.get(key) ?? [];
      const existing = entries.find(item => item.id === active.id);
      if (!existing && entries.length >= sessionLimit) return error(409, "Your saved sessions are full. Remove one to make room.");
      // Late responses may update the label but must not roll back the playback snapshot.
      const latest = existing && existing.revision > snapshot.revision ? existing : snapshot;
      const item = {
        id: active.id, title, note, createdAt: snapshot.createdAt, revision: latest.revision,
        tracks: latest === existing ? existing.tracks : tracks
      };
      await tx.put(key, [item, ...entries.filter(entry => entry.id !== item.id)]);
      return json({session: item});
    });
  }
  const id = path.slice(route.length + 1);
  if (request.method === "DELETE" && sessionIdPattern.test(id)) {
    return storage.transaction(async tx => {
      const entries = (await tx.get(key) ?? []).filter(item => item.id !== id);
      await tx.put(key, entries);
      return json({sessions: entries});
    });
  }
  return error(404, "Saved Studio action not found.");
}
