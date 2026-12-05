const maxBytes = 1024 * 1024;
const limits = {photo: 5, voice: 3};
const types = {photo: "image/jpeg", voice: "audio/mp4"};
const noStore = {"Cache-Control": "no-store"};

function json(value, status = 200) {
  return Response.json(value, {status, headers: noStore});
}

function error(status, message) {
  return json({error: message}, status);
}

async function readMedia(request) {
  if (!request.body || Number(request.headers.get("Content-Length")) > maxBytes) return null;
  const buffer = new Uint8Array(maxBytes);
  const reader = request.body.getReader();
  let length = 0;
  try {
    while (true) {
      const {value, done} = await reader.read();
      if (done) return length ? buffer.slice(0, length) : null;
      if (length + value.byteLength > maxBytes) {
        await reader.cancel();
        return null;
      }
      buffer.set(value, length);
      length += value.byteLength;
    }
  } finally {
    reader.releaseLock();
  }
}

function matchesFormat(bytes, kind) {
  if (kind === "photo") return bytes[0] === 255 && bytes[1] === 216 && bytes[2] === 255;
  return bytes.length >= 12 && bytes[4] === 102 && bytes[5] === 116 &&
    bytes[6] === 121 && bytes[7] === 112;
}

function loadIndex(storage, key) {
  return storage.get(key).then(value => value ?? {photos: [], voices: [], cover: null});
}

export async function spaceMedia(request, storage, spaceId) {
  const url = new URL(request.url);
  const path = url.pathname.slice("/space/media".length);
  const key = "media-index:" + spaceId;
  const objectKey = id => "media-file:" + spaceId + ":" + id;

  if (path === "" && request.method === "GET") return json(await loadIndex(storage, key));

  if (path === "/photo-order" && request.method === "PUT") {
    const order = await request.json().catch(() => null);
    return storage.transaction(async tx => {
      const index = await loadIndex(tx, key);
      const byId = new Map(index.photos.map(item => [item.id, item]));
      if (!Array.isArray(order?.ids) || order.ids.length !== byId.size ||
          new Set(order.ids).size !== byId.size || order.ids.some(id => !byId.has(id)) ||
          (order.cover != null && !byId.has(order.cover))) {
        return error(409, "Photos changed. Refresh the wall and try again.");
      }
      index.photos = order.ids.map(id => byId.get(id));
      index.cover = order.cover ?? index.photos[0]?.id ?? null;
      await tx.put(key, index);
      return json(index);
    });
  }

  if ((path === "/photo" || path === "/voice") && request.method === "POST") {
    const kind = path.slice(1);
    if (request.headers.get("Content-Type") !== types[kind]) {
      return error(415, kind === "photo" ? "Choose a JPEG photo." : "Choose an M4A recording.");
    }
    const payload = await readMedia(request).catch(() => null);
    if (!payload) return error(413, "Choose a file smaller than 1 MiB.");
    if (!matchesFormat(payload, kind)) return error(415, "This file doesn't match its media format.");
    const suppliedTitle = (url.searchParams.get("title") ?? "").trim().slice(0, 60);
    return storage.transaction(async tx => {
      const index = await loadIndex(tx, key);
      const group = kind === "photo" ? index.photos : index.voices;
      if (group.length >= limits[kind]) {
        return error(409, kind === "photo" ? "This space already has five photos." : "This space already has three recordings.");
      }
      const id = crypto.randomUUID();
      group.push({id, title: suppliedTitle || (kind === "photo" ? "Photo" : "Voice recording")});
      if (kind === "photo" && index.cover === null) index.cover = id;
      await tx.put(objectKey(id), payload);
      await tx.put(key, index);
      return json(index, 201);
    });
  }

  const id = /^\/file\/([a-f0-9-]{36})$/.exec(path)?.[1];
  if (!id || !["GET", "DELETE"].includes(request.method)) {
    return error(404, "Private Space media action not found.");
  }
  return storage.transaction(async tx => {
    const index = await loadIndex(tx, key);
    const photo = index.photos.some(item => item.id === id);
    if (!photo && !index.voices.some(item => item.id === id)) {
      return error(404, "This file is no longer in your space.");
    }
    if (request.method === "GET") {
      const payload = await tx.get(objectKey(id));
      if (!payload) return error(404, "This file is no longer in your space.");
      return new Response(payload, {headers: {
        ...noStore, "Content-Type": photo ? types.photo : types.voice, "X-Content-Type-Options": "nosniff"
      }});
    }
    index.photos = index.photos.filter(item => item.id !== id);
    index.voices = index.voices.filter(item => item.id !== id);
    if (index.cover === id) index.cover = index.photos[0]?.id ?? null;
    await tx.delete(objectKey(id));
    await tx.put(key, index);
    return json(index);
  });
}
