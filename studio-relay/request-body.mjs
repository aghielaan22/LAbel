export async function readBoundedBody(request, maxBytes) {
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
