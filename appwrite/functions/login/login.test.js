import assert from 'node:assert/strict';
import { generateKeyPairSync, randomBytes, sign } from 'node:crypto';
import { test } from 'node:test';
import { codeForStep, stepOf } from './code.js';
import { answer, box, service, twilio } from './index.js';

const example = Buffer.from('12345678901234567890');

test('the examples of RFC 4226 and RFC 6238', () => {
  assert.deepEqual(Array.from({ length: 10 }, (_, i) => codeForStep(example, i)), ['755224', '287082', '359152', '969429', '338314', '254676', '287922', '162583', '399871', '520489']);
  for (const [time, code] of [[59, '94287082'], [1111111109, '07081804'], [1111111111, '14050471'], [1234567890, '89005924'], [2000000000, '69279037'], [20000000000, '65353130']]) {
    assert.equal(codeForStep(example, Math.floor(time / 30), 8), code);
  }
});

test('a code stands for at least a minute, and works once', () => {
  const at = 1_800_000_000;
  const code = codeForStep(example, at / 30);
  assert.equal(stepOf(example, code, at), at / 30);
  assert.equal(stepOf(example, code, at - 1), at / 30);
  assert.equal(stepOf(example, code, at + 89), at / 30);
  assert.equal(stepOf(example, code, at + 90), null);
  assert.equal(stepOf(example, code, at + 10, at / 30), null);
});

test('a wrapped key opens only with the right secret', () => {
  const secret = randomBytes(32);
  const wrapped = box(secret).wrap(example);
  assert.deepEqual(box(secret).open(wrapped), example);
  assert.throws(() => box(randomBytes(32)).open(wrapped));
  assert.notEqual(box(secret).wrap(example), wrapped);
});

function world(more = {}) {
  const users = { u1: { $id: 'u1', phone: '+919876543210' }, u2: { $id: 'u2', phone: '+919000000000' }, guest: { $id: 'guest', phone: '' } };
  const phones = new Map(), tries = new Map(), ended = [];
  const server = {
    user: async (id) => users[id] ?? null,
    userByPhone: async (phone) => Object.values(users).find((u) => u.phone === phone) ?? null,
    ticket: async (id) => ({ ticket: `for-${id}`, secret: 's' }),
    endSession: async (user, session) => { ended.push(`${user}/${session}`); },
    phones: async (user) => [...phones.values()].filter((p) => p.user_id === user),
    phone: async (id) => phones.get(id) ?? null,
    savePhone: async (id, data) => { phones.set(id, { $id: id, ...data }); },
    changePhone: async (id, data) => { Object.assign(phones.get(id), data); },
    forgetPhone: async (id) => { phones.delete(id); },
    makeUser: async (phone) => (users[phone] = { $id: `new-${phone}`, phone }),
    count: async (id, max) => { const n = tries.get(id) ?? 0; if (n >= max) return false; tries.set(id, n + 1); return true; },
    clear: async (id) => { tries.delete(id); },
  };
  let clock = 1_800_000_000_000;
  const sent = [];
  const paths = service({ server, secret: randomBytes(32), now: () => clock, sendSms: async (phone, body) => { sent.push({ phone, code: body.match(/[0-9]{6}/)[0], body }); }, ...more });
  const ask = async (path, body, userId) => { const [reply, status] = await answer(paths, { path, method: 'POST', bodyText: JSON.stringify(body ?? {}), userId }, () => clock); return { status, ...reply }; };
  const phone = (deviceId) => {
    const pair = generateKeyPairSync('ec', { namedCurve: 'P-256' });
    const codeKey = randomBytes(20);
    const signs = (m) => sign('sha256', Buffer.from(m), pair.privateKey).toString('base64');
    return {
      deviceId, signs,
      enrol: (userId, sessionId = `s-${deviceId}`) => ask('/enrol', { deviceId, sessionId, label: deviceId, publicKey: pair.publicKey.export({ format: 'der', type: 'spki' }).toString('base64'), codeKey: codeKey.toString('base64'), signature: signs(`enrol:${deviceId}`) }, userId),
      code: () => codeForStep(codeKey, Math.floor(clock / 30_000)),
      again: async (userId) => { const { challenge } = await ask('/challenge'); return ask('/phone', { userId, deviceId, challenge, signature: signs(`phone:${challenge}`) }); },
    };
  };
  return { ask, phone, phones, ended, sent, pass: (ms) => { clock += ms; }, stored: () => JSON.stringify([...phones.values()]) };
}
const number = '+919876543210';

test('the code of one phone logs in another, once', async () => {
  const w = world(), old = w.phone('old');
  assert.equal((await old.enrol('u1')).status, 200);
  const code = old.code();
  const reply = await w.ask('/code', { phone: number, code });
  assert.equal(reply.ticket, 'for-u1');
  assert.ok(reply.time);
  assert.equal((await w.ask('/code', { phone: number, code })).status, 401);
  w.pass(30_000);
  assert.equal((await w.ask('/code', { phone: number, code: old.code() })).status, 200);
});

test('a wrong code, a wrong number and a number nobody has get the same answer', async () => {
  const w = world(), old = w.phone('old');
  await old.enrol('u1');
  const wrong = String((Number(old.code()) + 1) % 1e6).padStart(6, '0');
  const strip = ({ time, ...rest }) => rest;
  const a = strip(await w.ask('/code', { phone: number, code: wrong }));
  assert.deepEqual(a, { status: 401, error: 'wrong_code' });
  assert.deepEqual(strip(await w.ask('/code', { phone: '+919000000000', code: old.code() })), a);
  assert.deepEqual(strip(await w.ask('/code', { phone: '+918888888888', code: old.code() })), a);
});

test('ten wrong codes close the way until the number is proven again', async () => {
  const w = world(), old = w.phone('old');
  await old.enrol('u1');
  const wrong = String((Number(old.code()) + 1) % 1e6).padStart(6, '0');
  for (let i = 0; i < 10; i++) assert.equal((await w.ask('/code', { phone: number, code: wrong })).status, 401);
  assert.equal((await w.ask('/code', { phone: number, code: old.code() })).status, 429);
  w.pass(7 * 86_400_000);
  assert.equal((await w.ask('/code', { phone: number, code: old.code() })).status, 429);
  await old.enrol('u1');
  assert.equal((await w.ask('/code', { phone: number, code: old.code() })).status, 200);
});

test('a known phone logs in again by itself, an unknown one does not', async () => {
  const w = world(), mine = w.phone('mine'), other = w.phone('mine');
  await mine.enrol('u1');
  assert.equal((await mine.again('u1')).ticket, 'for-u1');
  // The same name, another key; and the right key for somebody else.
  assert.equal((await other.again('u1')).status, 401);
  assert.equal((await mine.again('u2')).status, 401);
  const { challenge } = await w.ask('/challenge');
  w.pass(61_000);
  assert.equal((await w.ask('/phone', { userId: 'u1', deviceId: 'mine', challenge, signature: mine.signs(`phone:${challenge}`) })).status, 401);
  const made = `${1_800_000_061_000}.abc.def`;
  assert.equal((await w.ask('/phone', { userId: 'u1', deviceId: 'mine', challenge: made, signature: mine.signs(`phone:${made}`) })).status, 401);
});

test('a removed phone can do nothing any more', async () => {
  const w = world(), lost = w.phone('lost'), kept = w.phone('kept');
  await lost.enrol('u1'); w.pass(1000); await kept.enrol('u1');
  const { phones } = await w.ask('/phones', {}, 'u1');
  assert.deepEqual(phones.map((p) => p.label), ['kept', 'lost']);
  assert.equal((await w.ask('/phones/remove', { id: phones[1].id }, 'u2')).status, 404);
  assert.equal((await w.ask('/phones/remove', { id: phones[1].id }, 'u1')).status, 200);
  assert.deepEqual(w.ended, ['u1/s-lost']);
  assert.equal((await lost.again('u1')).status, 401);
  assert.equal((await w.ask('/code', { phone: number, code: lost.code() })).status, 401);
  assert.equal((await w.ask('/code', { phone: number, code: kept.code() })).status, 200);
});

test('only somebody with a proven number can enrol, and with a key of their own', async () => {
  const w = world(), p = w.phone('p');
  assert.equal((await p.enrol(undefined)).status, 401);
  assert.equal((await p.enrol('guest')).status, 403);
  const other = w.phone('q');
  const stolen = generateKeyPairSync('ec', { namedCurve: 'P-256' }).publicKey.export({ format: 'der', type: 'spki' }).toString('base64');
  assert.equal((await w.ask('/enrol', { deviceId: 'q', publicKey: stolen, codeKey: randomBytes(20).toString('base64'), signature: other.signs('enrol:q') }, 'u1')).status, 400);
});

test('at most five phones, the longest unused goes', async () => {
  const w = world();
  for (let i = 0; i < 6; i++) { await w.phone(`p${i}`).enrol('u1'); w.pass(1000); }
  assert.deepEqual((await w.ask('/phones', {}, 'u1')).phones.map((p) => p.label), ['p5', 'p4', 'p3', 'p2', 'p1']);
});

test('nonsense is refused, not a crash', async () => {
  const w = world();
  for (const body of [null, {}, { phone: 5, code: [] }, { phone: number, code: '12345' }, { phone: 'x', code: '123456' }]) assert.equal((await w.ask('/code', body)).status, 400);
  assert.equal((await w.ask('/phone', { challenge: 'x' })).status, 401);
  assert.equal((await w.ask('/__proto__')).status, 404);
  assert.equal((await answer(service({ server: {}, secret: Buffer.alloc(32) }), { path: '/code', method: 'POST', bodyText: '{' }))[1], 400);
});

test('the six numbers from the SMS log in, once, and a new number gets an account', async () => {
  const w = world();
  const { ticket } = await w.ask('/sms', { phone: number });
  assert.equal(w.sent.length, 1);
  assert.equal(w.sent[0].phone, number);
  // Nobody can read the code out of the ticket the phone gets.
  assert.ok(!ticket.includes(w.sent[0].code));
  const { code } = w.sent[0];
  const wrong = String((Number(code) + 1) % 1e6).padStart(6, '0');
  assert.equal((await w.ask('/sms/confirm', { phone: number, ticket, code: wrong })).status, 401);
  assert.equal((await w.ask('/sms/confirm', { phone: '+919000000000', ticket, code })).status, 401);
  assert.equal((await w.ask('/sms/confirm', { phone: number, ticket, code })).ticket, 'for-u1');
  assert.equal((await w.ask('/sms/confirm', { phone: number, ticket, code })).status, 401);
  const other = await w.ask('/sms', { phone: '+917777777777' });
  assert.equal((await w.ask('/sms/confirm', { phone: '+917777777777', ticket: other.ticket, code: w.sent[1].code })).ticket, 'for-new-+917777777777');
});

test('five guesses for one SMS, ten minutes, four SMS an hour, and a limit for the day', async () => {
  const w = world({ smsPerDay: 6 });
  const { ticket } = await w.ask('/sms', { phone: number });
  const { code } = w.sent[0];
  const wrong = String((Number(code) + 1) % 1e6).padStart(6, '0');
  for (let i = 0; i < 5; i++) assert.equal((await w.ask('/sms/confirm', { phone: number, ticket, code: wrong })).status, 401);
  assert.equal((await w.ask('/sms/confirm', { phone: number, ticket, code })).status, 429);
  const late = await w.ask('/sms', { phone: number });
  w.pass(10 * 60_000 + 1);
  assert.equal((await w.ask('/sms/confirm', { phone: number, ticket: late.ticket, code: w.sent[1].code })).status, 401);
  const fresh = world({ smsPerDay: 5 });
  for (let i = 0; i < 4; i++) assert.equal((await fresh.ask('/sms', { phone: number })).status, 200);
  assert.equal((await fresh.ask('/sms', { phone: number })).status, 429);
  assert.equal((await fresh.ask('/sms', { phone: '+918888888881' })).status, 200);
  assert.equal((await fresh.ask('/sms', { phone: '+918888888882' })).status, 429);
  assert.equal(fresh.sent.length, 5);
});

test('a ticket cannot be made up', async () => {
  const w = world();
  const { ticket } = await w.ask('/sms', { phone: number });
  const [until, nonce, seal] = ticket.split('.');
  const { code } = w.sent[0];
  assert.equal((await w.ask('/sms/confirm', { phone: number, ticket: `${Number(until) + 1e9}.${nonce}.${seal}`, code })).status, 401);
  assert.equal((await w.ask('/sms/confirm', { phone: number, ticket: 'x', code })).status, 400);
});

test('the test number needs no SMS, and is no way into any other account', async () => {
  const w = world({ sendSms: null, test: { phone: '+919999900001', code: '828457' } });
  assert.deepEqual([(await w.ask('/sms', { phone: number })).status, (await w.ask('/sms', { phone: number })).error], [503, 'sms_not_set_up']);
  for (let i = 0; i < 2; i++) {
    const { ticket } = await w.ask('/sms', { phone: '+919999900001' });
    assert.equal((await w.ask('/sms/confirm', { phone: number, ticket, code: '828457' })).status, 401);
    assert.equal((await w.ask('/sms/confirm', { phone: '+919999900001', ticket, code: '828457' })).status, 200);
  }
});

test('only Indian mobile numbers are sent anything', async () => {
  const w = world();
  for (const phone of ['+14155550123', '+911234567890', '9876543210', '+9198765432100']) assert.equal((await w.ask('/sms', { phone })).status, 400);
  assert.equal(w.sent.length, 0);
});

test('without real Twilio values nothing is tried', () => {
  assert.equal(twilio({ sid: 'paste here', token: 'x', from: 'MG1' }), null);
  assert.equal(twilio({}), null);
  assert.equal(typeof twilio({ sid: 'AC' + '0'.repeat(32), token: 'x', from: 'MG1' }), 'function');
});
