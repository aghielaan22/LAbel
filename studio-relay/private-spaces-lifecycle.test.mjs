import assert from "node:assert/strict";
import test from "node:test";
import {PrivateSpaces, accountId} from "./private-spaces.mjs";

function makeStorage() {
  const data = new Map();
  return {
    data,
    async get(key) { return data.has(key) ? structuredClone(data.get(key)) : undefined; },
    async put(key, val) { data.set(key, structuredClone(val)); },
    async delete(key) { data.delete(key); },
    async list({prefix = ""} = {}) {
      const out = new Map();
      for (const [k, v] of data.entries()) {
        if (k.startsWith(prefix)) out.set(k, structuredClone(v));
      }
      return out;
    },
    async transaction(fn) { return fn(this); }
  };
}

function makeSpaceDO() {
  const storage = makeStorage();
  const state = {
    storage,
    blockConcurrencyWhile: fn => fn(),
    waitUntil: () => {}
  };
  return {storage, instance: new PrivateSpaces(state, {})};
}

async function req(doObj, path, keyHex, body = null, method = "POST") {
  const headers = new Headers({"Content-Type": "application/json"});
  const acct = await accountId(new Request("https://x", {headers: {Authorization: "Bearer " + keyHex}}));
  headers.set("X-Label-Account", acct);
  const r = await doObj.instance.fetch(new Request("https://relay.example" + path, {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined
  }));
  return {status: r.status, body: await r.json().catch(() => ({})), acct};
}

const keyA = "a".repeat(64);
const keyB = "b".repeat(64);
const keyC = "c".repeat(64);

test("owner can delete a Private Space and partner cannot", async () => {
  const doObj = makeSpaceDO();
  const created = await req(doObj, "/space/create", keyA, {name: "Our Space"});
  assert.equal(created.status, 200);
  const invite = await req(doObj, "/space/invite", keyA);
  const joined = await req(doObj, "/space/join", keyB, {code: invite.body.space.invite});
  assert.equal(joined.status, 200);

  // Seed push registrations + mixtape + media keys
  await doObj.storage.put("push:" + created.acct, [{id: "d1", token: "t1"}]);
  await doObj.storage.put("push:" + joined.acct, [{id: "d2", token: "t2"}]);

  const partnerDel = await req(doObj, "/space/delete", keyB);
  assert.equal(partnerDel.status, 403);

  const ownerDel = await req(doObj, "/space/delete", keyA);
  assert.equal(ownerDel.status, 200);
  assert.equal(ownerDel.body.deleted, true);

  // Both members & push registrations are gone
  assert.equal(await doObj.storage.get("member:" + created.acct), undefined);
  assert.equal(await doObj.storage.get("member:" + joined.acct), undefined);
  assert.equal(await doObj.storage.get("push:" + created.acct), undefined);
  assert.equal(await doObj.storage.get("push:" + joined.acct), undefined);

  const checkA = await req(doObj, "/space", keyA, null, "GET");
  const checkB = await req(doObj, "/space", keyB, null, "GET");
  assert.equal(checkA.body.space, null);
  assert.equal(checkB.body.space, null);
});

test("unpair immediately revokes partner access and push registration", async () => {
  const doObj = makeSpaceDO();
  await req(doObj, "/space/create", keyA, {name: "Duo"});
  const inv = await req(doObj, "/space/invite", keyA);
  const joined = await req(doObj, "/space/join", keyB, {code: inv.body.space.invite});
  await doObj.storage.put("push:" + joined.acct, [{id: "d2", token: "t2"}]);

  const unpaired = await req(doObj, "/space/unpair", keyA);
  assert.equal(unpaired.status, 200);
  assert.equal(unpaired.body.space.hasPartner, false);
  assert.equal(await doObj.storage.get("member:" + joined.acct), undefined);
  assert.equal(await doObj.storage.get("push:" + joined.acct), undefined);

  const checkB = await req(doObj, "/space", keyB, null, "GET");
  assert.equal(checkB.body.space, null);
});

test("rotate-key invalidates old member mapping and migrates push registration", async () => {
  const doObj = makeSpaceDO();
  const created = await req(doObj, "/space/create", keyA, {name: "Vault"});
  await doObj.storage.put("push:" + created.acct, [{id: "d1", token: "t1"}]);
  const newAcct = await accountId(new Request("https://x", {headers: {Authorization: "Bearer " + keyC}}));

  const rotated = await req(doObj, "/space/rotate-key", keyA, {newAccount: newAcct});
  assert.equal(rotated.status, 200);
  assert.equal(rotated.body.rotated, true);
  assert.equal(await doObj.storage.get("member:" + created.acct), undefined);
  assert.equal(await doObj.storage.get("push:" + created.acct), undefined);
  assert.ok(await doObj.storage.get("member:" + newAcct));
  assert.deepEqual(await doObj.storage.get("push:" + newAcct), [{id: "d1", token: "t1"}]);

  const oldCheck = await req(doObj, "/space", keyA, null, "GET");
  const newCheck = await req(doObj, "/space", keyC, null, "GET");
  assert.equal(oldCheck.body.space, null);
  assert.equal(newCheck.body.space.name, "Vault");
});

test("join rate limits repeated invalid invite attempts", async () => {
  const doObj = makeSpaceDO();
  for (let i = 0; i < 5; i++) {
    const r = await req(doObj, "/space/join", keyB, {code: "PS-" + String(i).repeat(32).slice(0, 32)});
    assert.equal(r.status, 404);
  }
  const limited = await req(doObj, "/space/join", keyB, {code: "PS-" + "9".repeat(32)});
  assert.equal(limited.status, 429);
});
