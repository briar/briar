import { test } from 'node:test';
import assert from 'node:assert/strict';
import { issue } from './token.mjs';
const stream = {generateUserToken: opts => opts};
test('requires a bearer token', async () => {
  await assert.rejects(issue('', () => assert.fail(), stream), /Authentication required/);
});
test('rejects unverified and invalid accounts', async () => {
  for (const claims of [{uid:'one'}, {uid:'bad id', email_verified:true}]) {
    await assert.rejects(issue('Bearer sample', () => claims, stream), /Invalid account/);
  }
});
test('uses only verified identity and a 15 minute token', async () => {
  const data = await issue('Bearer sample', async t => {
    assert.equal(t, 'sample'); return {uid:'one',email_verified:true};
  }, stream);
  assert.deepEqual(data,{userId:'one',token:{user_id:'one',validity_in_seconds:900}});
});
