// The server's half of the offline code: RFC 6238 over RFC 4226.
// The phone's half is android/shared/.../login/OfflineCode.kt; both are held to the same examples.
import { createHmac, timingSafeEqual } from 'node:crypto';

export const STEP_SECONDS = 30;

export function codeForStep(key, step, digits = 6) {
  const message = Buffer.alloc(8);
  message.writeBigInt64BE(BigInt(step));
  const mac = createHmac('sha1', key).update(message).digest();
  const from = mac[mac.length - 1] & 0x0f;
  return String((mac.readUInt32BE(from) & 0x7fffffff) % 10 ** digits).padStart(digits, '0');
}

/**
 * The half minute a code belongs to, or null. One ahead, for a phone that runs fast, and two
 * behind, for somebody who types slowly. A half minute that was used before does not count again.
 */
export function stepOf(key, code, seconds, usedStep = -1) {
  const now = Math.floor(seconds / STEP_SECONDS);
  let found = null;
  for (let step = now - 2; step <= now + 1; step++) {
    // All are compared, so that the time taken says nothing.
    const same = timingSafeEqual(Buffer.from(codeForStep(key, step)), Buffer.from(code));
    if (same && step > usedStep) found = step;
  }
  return found;
}
