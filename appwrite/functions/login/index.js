/**
 * Logging in with a mobile number.
 *
 *   POST /sms            has six numbers sent to a mobile number
 *   POST /sms/confirm    the six numbers                          -> login ticket
 *
 * And without an SMS, once a phone has proved its number:
 *
 *   POST /enrol          a logged-in phone hands over its public key and the key of its codes
 *   POST /code           number + the six digits another phone shows  -> login ticket
 *   POST /challenge      a known phone asks for something to sign
 *   POST /phone          ... and logs in again with the signature     -> login ticket
 *   POST /phones         the person's phones
 *   POST /phones/remove  one of them is lost
 *
 * See docs/10-login-and-offline-codes.md. No packages are needed: Node has all of it.
 *
 * Variables, set in the console and never in a file:
 *   LOGIN_SECRET  32 random bytes in base64. Changing it makes every stored key useless.
 *   TWILIO_SID    the account, AC...
 *   TWILIO_TOKEN  its auth token
 *   TWILIO_FROM   a messaging service (MG...), a number or a registered name
 *   SMS_TEXT      optional; {code} is where the numbers go. In India it has to be the registered text.
 *   SMS_PER_DAY   optional; how many SMS may be paid for in a day, 300 if not set
 *   TEST_LOGIN    optional; "+919999900001:123456" logs in with that code, and no SMS is sent
 * Scopes: users.read users.write sessions.write documents.read documents.write
 */
import { createCipheriv, createDecipheriv, createHash, createHmac, createPublicKey, randomBytes, randomInt, timingSafeEqual, verify } from 'node:crypto';
import { stepOf } from './code.js';

const DATABASE = 'poshan_db';
const PHONES = 'login_phones';
const TRIES = 'login_tries';
const MAX_PHONES = 5;
const MAX_WRONG = 10;
const CHALLENGE_MS = 60_000;
const SMS_MS = 10 * 60_000;
const SMS_PER_HOUR = 4;
const WRONG_PER_SMS = 5;

export class Refused extends Error {
  constructor(status, why) { super(why); this.status = status; this.why = why; }
}

const sha = (text) => createHash('sha256').update(text).digest('hex').slice(0, 36);

/** Everything that touches the server, so that the rules can be tested without one. */
export function appwrite({ endpoint, project, key }) {
  async function call(method, path, body) {
    const answer = await fetch(endpoint + path, {
      method,
      headers: { 'content-type': 'application/json', 'x-appwrite-project': project, 'x-appwrite-key': key },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    const text = await answer.text();
    const json = text ? JSON.parse(text) : {};
    if (!answer.ok) throw Object.assign(new Error(json.message ?? 'server'), { status: answer.status, type: json.type });
    return json;
  }
  const documents = (collection) => `/databases/${DATABASE}/collections/${collection}/documents`;
  const query = (list) => '?' + list.map((q, i) => `queries[${i}]=${encodeURIComponent(JSON.stringify(q))}`).join('&');
  const orNull = (promise) => promise.catch((e) => { if (e.status === 404) return null; throw e; });
  const equal = (attribute, value) => ({ method: 'equal', attribute, values: [value] });
  return {
    user: (id) => orNull(call('GET', `/users/${id}`)),
    userByPhone: async (phone) => (await call('GET', '/users' + query([equal('phone', phone)]))).users[0] ?? null,
    /** The account of a number that was just proven. Two phones at once make one account. */
    makeUser: async (phone) => {
      try {
        const user = await call('POST', '/users', { userId: 'unique()', phone });
        await call('PATCH', `/users/${user.$id}/verification/phone`, { phoneVerification: true });
        return user;
      } catch (e) {
        if (e.status !== 409) throw e;
        return (await call('GET', '/users' + query([equal('phone', phone)]))).users[0];
      }
    },
    ticket: async (id) => {
      const token = await call('POST', `/users/${id}/tokens`, { length: 64, expire: 60 });
      // With this the app makes its session. Appwrite 2.5 wants the person's id, not the token's.
      return { ticket: id, secret: token.secret };
    },
    endSession: (user, session) => orNull(call('DELETE', `/users/${user}/sessions/${session}`)),
    phones: async (user) => (await call('GET', documents(PHONES) + query([equal('user_id', user), { method: 'limit', values: [50] }]))).documents,
    phone: (id) => orNull(call('GET', `${documents(PHONES)}/${id}`)),
    savePhone: async (id, data) => {
      try {
        await call('POST', documents(PHONES), { documentId: id, data, permissions: [] });
      } catch (e) {
        if (e.status !== 409) throw e;
        await call('PATCH', `${documents(PHONES)}/${id}`, { data });
      }
    },
    changePhone: (id, data) => call('PATCH', `${documents(PHONES)}/${id}`, { data }),
    forgetPhone: (id) => orNull(call('DELETE', `${documents(PHONES)}/${id}`)),
    /**
     * Counts one more under this name and says whether that was still allowed. In one step on the
     * server and before anything is looked at, so that a hundred guesses at once are a hundred.
     */
    count: async (id, max) => {
      try {
        await call('POST', documents(TRIES), { documentId: id, data: { wrong: 0 }, permissions: [] });
      } catch (e) {
        if (e.status !== 409) throw e;
      }
      try {
        await call('PATCH', `${documents(TRIES)}/${id}/wrong/increment`, { value: 1, max });
        return true;
      } catch (e) {
        if (e.status === 400) return false;
        throw e;
      }
    },
    clear: (id) => orNull(call('DELETE', `${documents(TRIES)}/${id}`)),
  };
}

/** @return a function that has a text sent, or null when nobody has set up Twilio yet */
export function twilio({ sid, token, from }) {
  if (!/^AC[0-9a-f]{32}$/i.test(sid ?? '') || !token || !from) return null;
  return async (phone, body) => {
    const form = new URLSearchParams({ To: phone, Body: body, [from.startsWith('MG') ? 'MessagingServiceSid' : 'From']: from });
    const answer = await fetch(`https://api.twilio.com/2010-04-01/Accounts/${sid}/Messages.json`, {
      method: 'POST', body: form, headers: { authorization: 'Basic ' + Buffer.from(`${sid}:${token}`).toString('base64') },
    });
    if (!answer.ok) {
      const why = await answer.json().catch(() => ({}));
      throw Object.assign(new Error(`Twilio ${why.code ?? ''}`), { status: answer.status, sms: true });
    }
  };
}

/** The code keys lie in the database wrapped, with a key that is not in it. */
export function box(secret) {
  const key = createHash('sha256').update('wrap:').update(secret).digest();
  return {
    wrap(bytes) {
      const iv = randomBytes(12);
      const cipher = createCipheriv('aes-256-gcm', key, iv);
      return Buffer.concat([iv, cipher.update(bytes), cipher.final(), cipher.getAuthTag()]).toString('base64');
    },
    open(text) {
      const all = Buffer.from(text, 'base64');
      const opener = createDecipheriv('aes-256-gcm', key, all.subarray(0, 12));
      opener.setAuthTag(all.subarray(all.length - 16));
      return Buffer.concat([opener.update(all.subarray(12, all.length - 16)), opener.final()]);
    },
  };
}

const text = (value, max) => {
  if (typeof value !== 'string' || !value || value.length > max) throw new Refused(400, 'bad_request');
  return value;
};

/**
 * @param sendSms from [twilio], or null
 * @param test a number and its code, for showing the app without an SMS
 */
export function service({ server, secret, now = Date.now, sendSms = null, smsText = '{code} is your Poshan code. Do not tell it to anyone.', smsPerDay = 300, test = null }) {
  const keys = box(secret);
  const codeSeal = createHash('sha256').update('sms:').update(secret).digest();
  /** The code itself is written down nowhere: the ticket holds a seal that only fits with it. */
  const sealCode = (phone, start, code) => createHmac('sha256', codeSeal).update(`${phone}|${start}|${code}`).digest('base64url');
  const seal = (body) => createHmac('sha256', createHash('sha256').update('challenge:').update(secret).digest()).update(body).digest('base64url');

  function publicKeyOf(base64) {
    try {
      const key = createPublicKey({ key: Buffer.from(base64, 'base64'), format: 'der', type: 'spki' });
      if (key.asymmetricKeyType === 'ec') return key;
    } catch { /* told below */ }
    throw new Refused(400, 'bad_request');
  }
  const signed = (key, message, signature) => {
    try { return verify('sha256', Buffer.from(message), publicKeyOf(key), Buffer.from(signature, 'base64')); } catch { return false; }
  };
  const phoneId = (user, device) => sha(`${user}/${device}`);
  const known = (user) => { if (!user) throw new Refused(401, 'log_in_first'); return user; };

  return {
    async '/sms'({ body }) {
      const phone = text(body.phone, 16);
      if (!/^\+91[6-9][0-9]{9}$/.test(phone)) throw new Refused(400, 'bad_request');
      const isTest = test?.phone === phone;
      if (!isTest) {
        if (!sendSms) throw new Refused(503, 'sms_not_set_up');
        if (!(await server.count(sha(`hour:${phone}:${Math.floor(now() / 3_600_000)}`), SMS_PER_HOUR))) throw new Refused(429, 'too_many');
        // Somebody who runs through numbers would be paid for by us.
        if (!(await server.count(sha(`day:${Math.floor(now() / 86_400_000)}`), smsPerDay))) throw new Refused(429, 'too_many');
      }
      const code = isTest ? test.code : String(randomInt(1_000_000)).padStart(6, '0');
      if (!isTest) await sendSms(phone, smsText.replace('{code}', code));
      const start = `${now() + SMS_MS}.${randomBytes(12).toString('base64url')}`;
      return { ticket: `${start}.${sealCode(phone, start, code)}` };
    },

    async '/sms/confirm'({ body }) {
      const phone = text(body.phone, 16);
      const code = text(body.code, 6);
      const ticket = text(body.ticket, 200);
      const cut = ticket.lastIndexOf('.');
      const start = ticket.slice(0, cut);
      if (!/^\+[0-9]{8,15}$/.test(phone) || !/^[0-9]{6}$/.test(code) || !/^[0-9]+\.[A-Za-z0-9_-]{16}$/.test(start)) throw new Refused(400, 'bad_request');
      if (now() > Number(start.split('.')[0])) throw new Refused(401, 'wrong_code');
      if (!(await server.count(sha(`sms:${start}`), WRONG_PER_SMS))) throw new Refused(429, 'too_many');
      const expected = Buffer.from(sealCode(phone, start, code));
      const given = Buffer.from(ticket.slice(cut + 1));
      if (expected.length !== given.length || !timingSafeEqual(expected, given)) throw new Refused(401, 'wrong_code');
      // Good once. The test number can be shown again and again.
      if (test?.phone !== phone && !(await server.count(sha(`used:${start}`), 1))) throw new Refused(401, 'wrong_code');
      const user = (await server.userByPhone(phone)) ?? (await server.makeUser(phone));
      return server.ticket(user.$id);
    },

    async '/enrol'({ body, userId }) {
      const user = await server.user(known(userId));
      // An unnamed session has nothing to log in to again.
      if (!user?.phone) throw new Refused(403, 'no_number');
      const device = text(body.deviceId, 64);
      const publicKey = text(body.publicKey, 400);
      if (!signed(publicKey, `enrol:${device}`, text(body.signature, 200))) throw new Refused(400, 'bad_request');
      const codeKey = Buffer.from(text(body.codeKey, 64), 'base64');
      if (codeKey.length !== 20) throw new Refused(400, 'bad_request');
      const id = phoneId(user.$id, device);
      await server.savePhone(id, {
        user_id: user.$id, device_id: device, public_key: publicKey, code_key: keys.wrap(codeKey), used_step: 0,
        label: typeof body.label === 'string' ? body.label.slice(0, 60) : '', session_id: typeof body.sessionId === 'string' ? body.sessionId.slice(0, 64) : '', last_seen: now(),
      });
      const others = (await server.phones(user.$id)).filter((p) => p.$id !== id).sort((a, b) => b.last_seen - a.last_seen);
      for (const old of others.slice(MAX_PHONES - 1)) await server.forgetPhone(old.$id);
      await server.clear(sha(user.phone));
      return {};
    },

    async '/code'({ body }) {
      const phone = text(body.phone, 16);
      const code = text(body.code, 6);
      if (!/^\+[0-9]{8,15}$/.test(phone) || !/^[0-9]{6}$/.test(code)) throw new Refused(400, 'bad_request');
      if (!(await server.count(sha(phone), MAX_WRONG))) throw new Refused(429, 'too_many');
      // The same steps and the same answer for a number nobody has.
      const user = await server.userByPhone(phone);
      for (const p of await server.phones(user?.$id ?? 'nobody')) {
        const step = stepOf(keys.open(p.code_key), code, now() / 1000, p.used_step);
        if (step === null) continue;
        await server.changePhone(p.$id, { used_step: step });
        await server.clear(sha(phone));
        return server.ticket(user.$id);
      }
      throw new Refused(401, 'wrong_code');
    },

    async '/challenge'() {
      const body = `${now()}.${randomBytes(16).toString('base64url')}`;
      return { challenge: `${body}.${seal(body)}` };
    },

    async '/phone'({ body }) {
      const challenge = text(body.challenge, 200);
      const cut = challenge.lastIndexOf('.');
      const expected = Buffer.from(seal(challenge.slice(0, cut)));
      const given = Buffer.from(challenge.slice(cut + 1));
      const age = now() - Number(challenge.split('.')[0]);
      if (expected.length !== given.length || !timingSafeEqual(expected, given) || !(age >= 0 && age < CHALLENGE_MS)) throw new Refused(401, 'unknown_phone');
      const phone = await server.phone(phoneId(text(body.userId, 64), text(body.deviceId, 64)));
      if (!phone || !signed(phone.public_key, `phone:${challenge}`, text(body.signature, 200))) throw new Refused(401, 'unknown_phone');
      return server.ticket(phone.user_id);
    },

    async '/phones'({ userId }) {
      const list = await server.phones(known(userId));
      return { phones: list.sort((a, b) => b.last_seen - a.last_seen).map((p) => ({ id: p.$id, deviceId: p.device_id, label: p.label, lastSeen: p.last_seen })) };
    },

    async '/phones/remove'({ body, userId }) {
      const phone = await server.phone(text(body.id, 36));
      if (!phone || phone.user_id !== known(userId)) throw new Refused(404, 'unknown_phone');
      await server.forgetPhone(phone.$id);
      if (phone.session_id) await server.endSession(phone.user_id, phone.session_id);
      return {};
    },
  };
}

export async function answer(paths, { path, method, bodyText, userId }, now = Date.now) {
  try {
    const handler = method === 'POST' && Object.hasOwn(paths, path) ? paths[path] : null;
    if (!handler) throw new Refused(404, 'not_found');
    let body;
    try { body = bodyText ? JSON.parse(bodyText) : {}; } catch { throw new Refused(400, 'bad_request'); }
    return [{ ...(await handler({ body: body ?? {}, userId })), time: now() }, 200];
  } catch (e) {
    if (e.sms) return [{ error: 'sms_failed', why: e.message, time: now() }, 502];
    if (e instanceof Refused) return [{ error: e.why, time: now() }, e.status];
    throw e;
  }
}

export default async ({ req, res, error }) => {
  try {
    const env = process.env;
    const secret = Buffer.from(env.LOGIN_SECRET ?? '', 'base64');
    if (secret.length !== 32) throw new Error('LOGIN_SECRET is not set to 32 bytes');
    const [testPhone, testCode] = (env.TEST_LOGIN ?? '').split(':');
    const paths = service({
      server: appwrite({ endpoint: env.APPWRITE_FUNCTION_API_ENDPOINT, project: env.APPWRITE_FUNCTION_PROJECT_ID, key: req.headers['x-appwrite-key'] }),
      secret,
      sendSms: twilio({ sid: env.TWILIO_SID?.trim(), token: env.TWILIO_TOKEN?.trim(), from: env.TWILIO_FROM?.trim() }),
      smsText: env.SMS_TEXT || undefined,
      smsPerDay: Number(env.SMS_PER_DAY) || undefined,
      test: /^[0-9]{6}$/.test(testCode ?? '') ? { phone: testPhone, code: testCode } : null,
    });
    const [body, status] = await answer(paths, { path: req.path, method: req.method, bodyText: req.bodyText, userId: req.headers['x-appwrite-user-id'] });
    if (body.error === 'sms_failed') error(`${req.path}: ${body.why}`);
    return res.json(body, status);
  } catch (e) {
    // Never with a number, a code or a key in it.
    error(`${req.path}: ${e.status ?? ''} ${e.type ?? ''} ${e.message}`);
    return res.json({ error: 'server', time: Date.now() }, 500);
  }
};
