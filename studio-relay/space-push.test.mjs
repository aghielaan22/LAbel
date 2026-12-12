import assert from "node:assert/strict";
import {test} from "node:test";
import {notifySpacePartner, registerPush, shouldAlertChat} from "./space-push.mjs";
import worker from "./relay.mjs";

const env = {LABEL_FCM_SERVICE_ACCOUNT: "fake configuration"};
const recipient = "b".repeat(64);
const id = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee";
const token = "test-fcm:registration-token";
function store() {
  const values = new Map();
  const storage = {
    get: async key => values.get(key),
    put: async (key, value) => values.set(key, value),
    delete: async key => values.delete(key),
    transaction: async run => run(storage)
  };
  return storage;
}

test("a member's registered devices alone receive alerts, and chat bursts are coalesced", async () => {
  const storage = store();
  const response = await registerPush(storage, recipient, {device: id, token}, true);
  assert.deepEqual(await response.json(), {enabled: true});
  const attempts = [];
  const fake = async (_env, device, kind) => (attempts.push([device, kind]), true);
  await notifySpacePartner(storage, env, "c".repeat(64), "chat", fake);
  await notifySpacePartner(storage, env, recipient, "chat", fake);
  await notifySpacePartner(storage, env, recipient, "chat", fake);
  await notifySpacePartner(storage, env, recipient, "listen", fake);
  assert.deepEqual(attempts, [[{id, token}, "chat"], [{id, token}, "listen"]]);
  await registerPush(storage, recipient, {device: id, token: null}, true);
  assert.equal(await storage.get("push:" + recipient), undefined);
});

test("live chat presence suppresses alerts for that recipient and expires", () => {
  const active = {readyState: 1, deserializeAttachment: () => ({account: recipient, chatVisibleUntil: 900})};
  assert.equal(shouldAlertChat([active], recipient, 899), false);
  assert.equal(shouldAlertChat([active], recipient, 900), true);
  assert.equal(shouldAlertChat([active], "c".repeat(64), 899), true);
  active.readyState = 3;
  assert.equal(shouldAlertChat([active], recipient, 899), true);
});

test("expired device tokens are removed and internal alert route is private", async () => {
  const storage = store();
  assert.deepEqual(await (await registerPush(storage, recipient, {device: id, token}, false)).json(), {enabled: false});
  await registerPush(storage, recipient, {device: id, token}, true);
  await notifySpacePartner(storage, env, recipient, "chat", async () => false);
  assert.equal(await storage.get("push:" + recipient), undefined);
  const response = await worker.fetch(new Request("https://example.com/_notify-private", {
    method: "POST",
    body: JSON.stringify({recipient})
  }), {});
  assert.equal(response.status, 404);
});
