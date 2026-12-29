# 10 — Login, with and without internet

> **Status.** Part 1 of §9 is in the app since 0.37.0: the number, the SMS code, going on
> without either, and the reminder (`data/remote/Login.kt`, `ui/screens/LoginScreens.kt`).
> Parts 2 and 3, the offline codes and fetching records on a new phone, are design only.
> Somebody who has not logged in is still backed up, if they agreed, through an unnamed session
> ([07](07-data-and-sync.md) §2.1).

---

## 1. The idea in one minute

A family can start using Poshan with no internet at all. The app gives the phone its own secret
key on the first day, keeps it locked inside the phone, and makes a new six-digit code from it
every 30 seconds, the way Google Authenticator does.

The first time there is internet, the person logs in with an SMS. That proves the number, and
at that moment the phone hands its key to our server once. From then on the server can work out
the same codes by itself. So:

* the phone shows a valid code **without internet**;
* that code logs the same person in on **another phone, without an SMS**;
* the phone itself never has to log in by hand again.

### What no design can do

Two sides can only make the same code if both hold the same key, and a key cannot travel
without a connection. A person who has never been online is therefore known to their own phone
and to nobody else. The app does not pretend otherwise: it works fully, keeps everything, and
finishes the login at the first connection.

---

## 2. What is on each side

```mermaid
flowchart LR
  subgraph Phone
    K[Code key<br/>160 random bits]
    D[Phone key pair<br/>private half cannot leave]
    C[Clock note<br/>server time against phone time]
    R[(Records)]
  end
  subgraph Server["Our Appwrite server"]
    A[Accounts and sessions]
    F[Function: login]
    P[(phones)]
    DB[(poshan_db)]
  end
  SMS[Twilio SMS]
  A --> SMS
  Phone -- SMS code, session --> A
  Phone -- key handed over once, codes, signatures --> F
  F --> P
  F -- login token --> A
  R -- records, if the person agreed --> DB
```

| On the phone | How it is kept | Why |
|---|---|---|
| Code key `K` | 20 bytes from `SecureRandom`, encrypted with an AES key in Android Keystore | makes the six-digit codes |
| Phone key pair | ECDSA P-256 made inside Android Keystore, not exportable | lets this phone log in again silently, whatever its clock says |
| Clock note | server time, `elapsedRealtime`, boot count | keeps codes right on a phone whose clock is wrong |
| Records | as today ([07](07-data-and-sync.md) §1) | the phone is always the master copy |

| On the server | Contents | Who can read it |
|---|---|---|
| `login_phones` | `user_id`, `device_id`, `public_key`, `code_key` (AES-GCM, wrapped with a key that exists only as a function variable), `used_step`, `label`, `session_id`, `last_seen` | the function only; no client permission at all |
| `login_tries` | how many wrong codes for a number, named by its hash | the function only |
| Accounts | Appwrite accounts with a phone number | Appwrite |

**One key per phone, not per person.** A lost phone is removed without touching the others, and
no key is ever sent back from the server. The server tries the keys of the person's phones, at
most five.

---

## 3. The code

RFC 6238 (TOTP) over RFC 4226 (HOTP), exactly as in authenticator apps:

```
step = floor(correct_time_in_seconds / 30)
mac  = HMAC-SHA1(K, step as 8 bytes, big-endian)
code = (31 bits of mac, chosen by its last 4 bits) mod 1 000 000, padded to 6 digits
```

It lives in the shared module, so that the iPhone app gets it too, and is tested against the
vectors printed in both RFCs. The server function runs the same vectors.

* The server accepts the present code, one ahead and two behind. A slow reader has at least a
  minute.
* A code works once: a step at or below `used_step` is refused.

### The clock

Codes depend on the time, and phones that are rarely online drift or are set by hand. At every
connection the app notes the server's time beside `elapsedRealtime`, which runs on while the
phone sleeps and which nobody can change.

| Situation | Time used |
|---|---|
| Not restarted since the note | server time + elapsed time: right even if the clock is changed |
| Restarted since | phone clock + last known difference |
| Never online | phone clock; nobody checks these codes yet |

If the clock is still too far off, the code is refused and the person is offered the SMS. The
silent login on the same phone (§4.4) does not use the clock at all.

---

## 4. The flows

### 4.1 New person, with internet

```mermaid
sequenceDiagram
  actor P as Person
  participant A as App
  participant S as Appwrite
  participant F as Function
  P->>A: types number
  A->>S: createPhoneToken
  S-->>P: SMS with 6 digits
  P->>A: types them, or the phone fills them in
  A->>S: createSession
  A->>F: enrol: device id, public key, K, signature
  F-->>A: done, and the server time
  A->>P: goes on to privacy
```

### 4.2 New person, no internet

1. The app makes `K`, the phone key pair and a local id, at once and unseen.
2. The number page says there is no internet and that login can wait. A number typed now is
   kept, marked as not yet checked.
3. Everything works. Records are stored on the phone under the local id.
4. When a connection appears, Home shows a card and, if notifications are allowed, one quiet
   notice. One touch leads into 4.1 with the number filled in.
5. Records made before the login are kept and saved under the account. Nothing is typed twice.

*Why login is not finished without the person:* the SMS has to be seen by whoever holds the
number. That is what proves it.

### 4.3 Second phone, with a code instead of an SMS

```mermaid
sequenceDiagram
  actor P as Person
  participant O as Old phone, may be offline
  participant N as New phone, online
  participant F as Function
  P->>O: opens "Your code"
  O-->>P: 482 913
  P->>N: number and code
  N->>F: code login
  F->>F: works out the codes of this person's phones
  F-->>N: one-time login token
  N->>N: createSession, then its own keys are enrolled
  N->>P: "Getting your records"
```

The new phone needs internet for this. With both phones offline nobody can check the code, so
the new phone starts as in 4.2.

### 4.4 The same phone, later

Appwrite sessions end. When one does, the app asks the function for a random number, signs it
with the phone key and receives a login token. The person sees nothing. This is also why the
code page is needed only for a second phone.

### 4.5 Lost phone

On any other phone: Profile → My phones → Remove. Its key, its codes and its sessions stop
working at the server at once. With no other phone: log in by SMS on a new one, then remove it.

### 4.6 Phones that already use Poshan

They have an unnamed session that owns their backup, and nobody can reach its records once it
ends. So before the login the app takes back what it sent and still has itself, ends that
session, logs in, and sends everything again under the number
(`AppwriteSyncRepository.withdraw`). A record the phone no longer has is left alone: the
server's copy is then the only one. If anything fails the phone still has everything.

---

## 5. Records

* **Agreeing stays separate from logging in.** Logging in proves a number. The copy on the
  server is part of what is agreed to on the privacy page, which says so in its first line and
  in full behind "Read the full text". The switch on Home stops it. Somebody who was asked
  separately, before 0.38.0, and said no, keeps that answer.
* **Up** works as today: only what changed, one record at a time.
* **Down is new.** Until now the app only sends. After a login it also fetches records it does
  not have, from `record_json`, by their ids. If both sides changed the same record, the newer
  edit stays. A deleted child stays deleted.

---

## 6. The function `login`

Written in `appwrite/functions/login`, tested with `node --test`. The app logs in through it alone.

| Path | Needs | Does |
|---|---|---|
| `POST /sms` | number | sends six numbers by SMS and returns a sealed ticket; nothing is stored |
| `POST /sms/confirm` | number, ticket, the six numbers | returns a one-time token |
| `POST /enrol` | a session proven by SMS or token | stores the phone's public key and its wrapped `K` |
| `POST /code` | number, code | checks the code, returns a one-time token |
| `POST /challenge`, `POST /phone` | device id, signature | silent login of a known phone |
| `POST /phones`, `POST /phones/remove` | a session | the person's phones; removes one and its sessions |

Tokens come from `users.createToken` (long secret, one minute) and are exchanged by the app with
`createSession`, with the person's id and the secret. Every reply carries the server time.

### Why not Appwrite's own authenticator support

It is a second step after a normal login, and the server creates its key while the phone is
online. It can neither start offline nor replace the SMS.

---

## 7. What could go wrong

| Attack or fault | Answer |
|---|---|
| Guessing codes | ten wrong codes switch code login off for that number until an SMS login. With two phones that is about 1 chance in 12,000 in all |
| Asking which numbers have accounts | the same answer, in the same time, for all |
| Reading a code over someone's shoulder | works once, for about a minute, and the owner's phones are told of every new phone |
| Somebody calls and asks for the code | the code page says never to tell it to a caller |
| Stolen database | the code keys are wrapped with a key that is not in it |
| Copied app data | the wrapping key and the private key stay in the phone's Keystore |
| SMS costs driven up on purpose | a limit for each number and one for the whole day (`SMS_PER_DAY`) |
| SMS never arrives | "Send again" after 30 seconds, code from another phone, or continue without |
| Shared phone in a family | everyone with the phone sees its records, as today. A phone lock is the protection |

---

## 8. Every screen

The words people see. No "key", "sync", "server", "OTP" or "authenticate" on any of them.
Hindi and Telugu are written with the screens, not translated afterwards.

| # | Screen | When | Title | Text | Buttons |
|---|---|---|---|---|---|
| L1 | Mobile number | setup | Your mobile number | We send you an SMS to check it is you. | Send SMS · Continue without a number |
| L1b | the same, no internet | setup | Your mobile number | There is no internet right now. You can use everything and log in later. | Continue |
| L2 | Continue without a number | after L1 | You can log in later | Everything works without internet. When you have internet, log in with your number. Your records are then safe, also if you change your phone. | OK, continue · Go back |
| L3 | Enter the code | after L1 | Enter the 6 numbers | We sent them to 98765 43210. | Continue · Send again · Change number · I have Poshan on another phone |
| L4 | Wrong code | L3 | Enter the 6 numbers | These numbers are not right. Please look again. | Continue · Send again |
| L5 | Too many tries | L3 | Please wait a little | Try again in 15 minutes. You can use Poshan until then. | Continue without a number |
| L6 | Code from the other phone | L3 | Look at your other phone | Open Poshan there, touch Profile, then Your code. Type the numbers here. | Continue · Send me an SMS |
| L7 | Internet is back | Home card | Internet is back | Log in now, so that your records are safe. | Log in · Later |
| L8 | Saving | after login | Saving your records | 3 of 7 | none; goes on by itself |
| L9 | Getting records | new phone | Getting your records | This takes a moment. | none; goes on by itself |
| L10 | Your code | Profile | Your code | Use it to log in on another phone. Never tell it to anyone who calls you. | none; six large digits and a ring that runs down |
| L10b | the same, never logged in | Profile | Your code | Your code will be ready after you log in for the first time. | Log in |
| L11 | My phones | Profile | My phones | This phone · Redmi 9, last used yesterday | Remove |
| L12 | New phone notice | notification | Poshan was opened on another phone | If this was not you, touch here. | opens L11 |

---

## 9. Order of work

1. **Number and SMS** (L1–L5, L7): login, continuing without internet, the reminder. *Built.*
2. **Keys and codes** (L6, L10, L11): function, `login_phones`, silent login, second phone. *Built.*
   The notice on the old phone (L12) is not.
3. **Records on a new phone** (L8, L9): fetching.

Each part is complete by itself. After the first, the app can be shown with a real login.

### Tests that must pass

* RFC 4226 and RFC 6238 vectors, on the phone and in the function.
* Clock changed by hand, phone restarted, never online.
* A code used twice, an old code, eleven wrong codes.
* Aeroplane mode from installation to the first report, then login: every record arrives once.
* A second phone gets every record; a removed phone gets none.

---

## 10. Setting up the server

The function sends the SMS itself, so Appwrite's own SMS settings and its `.env` file are not
used. Two collections in the app's database, without permissions for anybody but the function:

* `login_phones`: `user_id`, `device_id`, `public_key`, `code_key`, `label`, `session_id`,
  `used_step`, `last_seen`; an index on `user_id`
* `login_tries`: `wrong`

The function: id `login`, Node 22, entry `index.js`, run by anyone, 15 seconds, scopes
`users.read`, `users.write`, `sessions.write`, `documents.read`, `documents.write`. Its variables:

| Variable | What |
|---|---|
| `LOGIN_SECRET` | 32 random bytes in base64. Made once and never changed: all codes hang on it |
| `TWILIO_SID`, `TWILIO_TOKEN` | the account and its token, from the Twilio console |
| `TWILIO_FROM` | the messaging service, starting with `MG`, or a number |
| `SMS_TEXT`, `SMS_PER_DAY` | may be left out |
| `TEST_LOGIN` | may be left out: `+91…:123456`, a number that needs no SMS. Remove it before the app is for everyone |

The token belongs in that variable and nowhere else: not in this repository, not in a chat.

**India.** A name such as "Poshan" as sender has to be registered with the Indian operators
(DLT), together with the text of the message. Without it the name is replaced by a random
number, and delivery is not certain. Twilio's page:
<https://www.twilio.com/en-us/guidelines/in/sms>.

Appwrite: [phone login](https://appwrite.io/docs/products/auth/phone-sms) ·
[custom tokens](https://appwrite.io/docs/products/auth/custom-token) ·
[function variables](https://appwrite.io/docs/products/functions/develop).
Standards: [RFC 4226](https://www.rfc-editor.org/rfc/rfc4226) ·
[RFC 6238](https://www.rfc-editor.org/rfc/rfc6238).
