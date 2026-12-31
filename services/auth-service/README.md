# auth-service

User accounts, authentication and authorization for TicketFlow.

| | |
|---|---|
| Port | `8081` (`AUTH_SERVICE_PORT`) |
| Database | `auth_db` (PostgreSQL), user `auth_service` |
| Schema | Managed by Flyway: [`db/migration`](src/main/resources/db/migration) |
| Health | `GET /actuator/health` |

## API
### `POST /api/v1/auth/register`
```json
{ "email": "ana@example.com", "password": "violet-tram-orbit-77" }
```
- `202 Accepted` with the same body whether the e-mail is new or already registered, so the API does not reveal
  which e-mails have an account (user enumeration). The password is hashed in both cases, so the response time is
  the same too.
- `429 Too Many Requests` with `Retry-After` when too many passwords are being hashed at the same time
  (`auth.password-hashing.max-concurrent`, default: number of CPUs). Per-client rate limiting comes with #16.
- `400 Bad Request` as `application/problem+json` (RFC 9457), listing the invalid fields without echoing their values:
```json
{ "status": 400, "title": "Invalid request", "detail": "The request has invalid fields.",
  "errors": [ { "field": "password", "message": "is too common or has appeared in a data breach" } ] }
```

A new account receives a verification e-mail. If the e-mail already has an account, its owner receives a
notice instead ("someone tried to sign up with your e-mail"). Both are sent in the background after the database
commit, so they do not change the response or its timing.

### `POST /api/v1/auth/verify-email`
```json
{ "token": "<token from the link>" }
```
The link in the e-mail points to the frontend: `http://localhost:4200/verify-email#token=...`. The token is in the URL
fragment (`#`), which browsers never send to a server, and the frontend sends it in this POST body (a GET link
would leave it in access logs and could be used up by e-mail link scanners).
- `204 No Content`: the account is now `ACTIVE`.
- `400 Bad Request`: same answer for an unknown, malformed, expired or already used token.

### `POST /api/v1/auth/verify-email/resend`
```json
{ "email": "ana@example.com" }
```
Sends a new link to an account that is still pending and invalidates the previous links. Always `202` with the same
body, whether or not the e-mail has a pending account. The lookup runs in the background, so the response time is
the same too.

### `POST /api/v1/auth/login`
```json
{ "email": "ana@example.com", "password": "violet-tram-orbit-77" }
```
- `200 OK` (`Cache-Control: no-store`):
  `{ "accessToken": "<JWT>", "tokenType": "Bearer", "expiresIn": 900, "refreshToken": "<opaque>", "refreshExpiresIn": 604800 }`
- `401`: same answer for an unknown e-mail and a wrong password (same response time too).
- `403 Account not active` / `403 Account locked`: only when the password is **correct**. The account status is
  checked after the password, so it reveals nothing to someone who does not know it.

### `POST /api/v1/auth/refresh`
```json
{ "refreshToken": "<refresh token>" }
```
Returns a new access token **and a new refresh token** (same body as login). The presented refresh token stops
working. `401` for any unusable token (unknown, expired, revoked, reused, or the account is no longer active).

### `POST /api/v1/auth/logout`
```json
{ "refreshToken": "<refresh token>" }
```
Ends that session (device). Always `204`, also for an unknown or already revoked token.

### `POST /api/v1/auth/logout-all`
Requires `Authorization: Bearer <accessToken>`. Ends every session of the user ("log out from all devices"). `204`.

### `POST /api/v1/auth/password/forgot`
```json
{ "email": "ana@example.com" }
```
Always `202` with the same body, whether or not the e-mail has an account. If it belongs to an **active** account, a
reset link is e-mailed (in the background, so the response time is the same too).

### `POST /api/v1/auth/password/reset`
```json
{ "token": "<token from the e-mail link>", "newPassword": "<new password>" }
```
- `204`: password changed, **every session ended** (refresh tokens revoked), and a "password changed" notice e-mailed.
- `400 Invalid reset link`: same answer for unknown, expired, used or malformed tokens, or an account that is no
  longer active. `400` with `errors` if the new password breaks the password policy (the link still works then).

### `GET /api/v1/users/me`
Requires `Authorization: Bearer <accessToken>`. Returns the account of the token's user; `401` without a valid token,
`403` if the account is no longer active.

### `GET /.well-known/jwks.json`
The public signing key as a JWK Set, so other services can validate access tokens without any shared secret.

**Password policy** (NIST SP 800-63B): 12 to 128 characters, and not in a list of about 47,000 common and breached
passwords ([source](src/main/resources/security/README.md)). No composition rules such as "one symbol".

## Access tokens (JWT)
- **RS256**: signed with an RSA private key that only the auth-service has; anyone can verify with the public key.
- Valid for **15 minutes** (`auth.jwt.access-token-ttl`); clients get a new one with the refresh token.
- Claims: `sub` (user id), `roles`, `iss`, `aud` (`ticketflow`), `iat`, `exp`, `jti`. **No e-mail or other personal
  data**: a JWT is signed, not encrypted, so anyone holding it can read it.
- Incoming tokens are checked for signature, expiry, issuer and audience; unsigned (`alg: none`) and tampered
  tokens are rejected.
- `kid` is the RFC 7638 thumbprint of the public key, so it changes automatically when the key is rotated.
- **Revocation window:** other services validate the token on its own, without calling the auth-service, so a token
  issued before an account was locked or disabled keeps working there until it expires (at most 15 minutes). This is
  why access tokens are short-lived. The auth-service's own `/users/me` checks the account status on every call.
- **Key rotation (planned):** consumers may cache the JWKS for 15 minutes and tokens live 15 minutes, so a new key
  must be published next to the previous public key for at least 30 minutes before the old one is removed.

## Security audit log
Security events are stored in the `audit_events` table: who acted, on whom, when and from which IP.

| Event | When |
| --- | --- |
| `USER_REGISTERED`, `EMAIL_VERIFIED` | Sign-up and e-mail confirmation |
| `LOGIN_SUCCEEDED`, `LOGIN_FAILED` (`reason=...`) | Every login attempt that reaches the password check |
| `LOGIN_LOCKOUT_STARTED` | Too many failed logins for one e-mail |
| `SESSION_ENDED`, `ALL_SESSIONS_ENDED` | Logout, logout everywhere, password reset, admin suspension or role removal |
| `REFRESH_TOKEN_REUSE_DETECTED` | A replaced refresh token was used again (possible theft); the session was revoked |
| `PASSWORD_RESET_REQUESTED`, `PASSWORD_CHANGED` | Password reset |
| `ACCOUNT_STATUS_CHANGED`, `ROLE_GRANTED`, `ROLE_REVOKED`, `ADMIN_SEEDED` | Admin actions (only real changes) |

- **No sensitive data:** never passwords, tokens or e-mails. Events for an e-mail that may not have an account (failed
  login, lockout, reset request) keep only an HMAC-SHA-256 of the normalized e-mail, keyed with
  `AUTH_AUDIT_EMAIL_HASH_KEY` (32+ bytes, from a secret manager, never committed; required in production). A plain hash
  would not be enough: e-mails are easy to guess, so anyone with a database dump could test a list of candidates.
  Without the key they cannot. An admin can still search by e-mail. Locally, without the key, a temporary one is
  generated at startup.
- **Consistent:** events about a user are written in the same transaction as the change, so a refused or rolled-back
  admin action leaves no event, and a change never happens without its event. Attempts for an e-mail are written in
  their own transaction and never fail the request: an audit outage cannot turn a failed login into a 500.
- **Tamper-resistant:** database triggers refuse any `UPDATE`, `TRUNCATE`, and `DELETE` of events younger than 30
  days. The retention job deletes events older than `AUTH_AUDIT_RETENTION` (default `365d`, at least `30d`) in small
  batches, on its own schedule `AUTH_AUDIT_CLEANUP_CRON`, because client IPs are personal data. In production, run the
  service with a database role that does not own the schema (migrations under a separate role), so it cannot disable
  the triggers either.
- **Admins only:** `GET /api/v1/admin/audit-events?userId=&email=&type=&from=&to=&page=&size=` (newest first, size
  1–200). `userId` matches the actor or the target; `email` is hashed with the same key before the search.

## HTTP hardening
- **Security headers** on every response: `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'; ...`
  (the API returns only JSON, so nothing may load), `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`,
  `Referrer-Policy: no-referrer`, `Permissions-Policy`, `Cross-Origin-Opener-Policy` and `Cross-Origin-Resource-Policy`.
  `Strict-Transport-Security` (1 year, subdomains) is sent on HTTPS requests. Responses are `no-store`, except the
  public JWKS.
- **CORS:** browsers may call the API only from the exact origins in `AUTH_CORS_ALLOWED_ORIGINS` (comma-separated,
  default `http://localhost:4200`); wildcards are refused at startup. No credentials (the API uses bearer tokens, not
  cookies), only the methods and headers it uses. Other origins get `403`.
- **Request size:** bodies over 16 KB get `413` before they are parsed, also when sent chunked; headers over 16 KB are
  refused by Tomcat.
- **Errors never expose internals:** fixed texts in RFC 9457 problem responses, no exception class, message, stack
  trace or HTML error page. The full error goes to the log only.
- **Log masking** (safety net): every log line and stack trace goes through `LogMasker`, which hides passwords and
  other secrets in `key=value` or JSON form, bearer tokens, JWTs, card numbers (Luhn-checked, last 4 digits kept) and
  e-mail addresses (`l***@example.com`). The code never logs these on purpose; this catches mistakes such as a library
  putting a connection string or a request body in an exception message.

## Roles and admin API (RBAC)
Roles: `CUSTOMER` (default for new accounts), `ORGANIZER` (creates events) and `ADMIN`. They travel in the access
token's `roles` claim and are enforced with `@PreAuthorize`, on the admin **controller and service** (so no other code
path reaches those operations without the role). No token → `401`; a token without the role → `403`.

All under `/api/v1/admin/users`, `ADMIN` only:

| Method and path | What it does |
|---|---|
| `GET /?status=ACTIVE&page=0&size=20` | Lists users, newest first (`size` 1–100). Never includes password hashes. |
| `GET /{id}` | One user. |
| `PUT /{id}/status` `{ "status": "LOCKED" }` | `ACTIVE`, `LOCKED` or `DISABLED`. Locking or disabling ends the user's sessions. |
| `PUT /{id}/roles/{role}` | Grants a role. It shows up in the user's next token. |
| `DELETE /{id}/roles/{role}` | Removes a role and ends the user's sessions. |

Guard rails (`409 Action not allowed`):
- **There is always at least one active admin.** Locking, disabling or demoting an admin is refused if no other active
  admin would be left. These changes are serialized by a PostgreSQL advisory lock, so two admins demoting each other
  at the same time cannot both succeed.
- An admin cannot change their own status or remove their own `ADMIN` role.
- A user keeps at least one role, and no account goes back to pending verification.
- Setting a pending account to `ACTIVE` verifies it by hand (for example for a support case).

The calling admin must still be an **active admin in the database**, not only in their token: an admin who was locked
or demoted gets `403` at once, even though their access token has not expired yet.
Every admin action is logged with the admin's id, the target user's id and the change (no e-mails).

Rights taken away apply at the next login: refresh tokens are revoked at once, while access tokens already issued
expire within 15 minutes (see the revocation window).

### First admin account
Set `ADMIN_SEED_EMAIL` and `ADMIN_SEED_PASSWORD` (environment or secret manager, **never committed**) and start the
service: it creates an active admin account. Then **remove `ADMIN_SEED_PASSWORD`** from the environment.
- It only creates. If the e-mail is already registered, nothing changes: an existing account is never promoted to
  admin, since anyone could have registered that e-mail first.
- The password must follow the normal password policy, or the service refuses to start (the password is never logged).
- Several instances starting together create it once (unique e-mail).

## Password reset
- Token: 256 bits from `SecureRandom`, sent in the URL fragment (`/reset-password#token=...`), so it never reaches
  server logs or `Referer` headers. Only its **SHA-256 hash** is stored (`password_reset_tokens`).
- **Single use**, valid **30 minutes** (`auth.password-reset.token-validity`). A new request invalidates older links.
- Only **active** accounts get a link: a pending account verifies its e-mail first, and a locked or disabled account
  cannot be reopened through a reset.
- An invalid token is rejected before the new password is hashed, so it costs no Argon2id work. The token row is
  locked while it is used, so a link works once even with concurrent requests.
- After a reset, every refresh token is revoked. Access tokens already issued expire within 15 minutes (see the
  revocation window).
- Rate limited: 5 requests per 15 minutes per IP and 3 per e-mail for `forgot`; `reset` shares the token endpoints'
  limit.

## Expired token cleanup
Every night (03:17 UTC, `auth.token-cleanup.cron`), verification, password reset and refresh tokens that expired more
than 7 days ago (`auth.token-cleanup.retention`) are deleted, so the tables do not grow forever and token history is
not kept longer than needed. Every instance runs it; the deletes are idempotent.

## Brute-force protection
State lives in Redis (Bucket4j token buckets), so the limits hold across every instance of the service.

| Endpoint | Limit (default, `auth.rate-limit.*`) |
|---|---|
| `POST /login` | 20 per minute per IP, and 10 per 15 minutes per e-mail (from any IP) |
| `POST /register` | 10 per hour per IP |
| `POST /verify-email/resend` | 5 per 15 minutes per IP, and 3 per 15 minutes per e-mail |
| `POST /password/forgot` | 5 per 15 minutes per IP, and 3 per 15 minutes per e-mail |
| `POST /refresh`, `/logout`, `/verify-email`, `/password/reset` | 60 per minute per IP |

- Over the limit: `429 Too many requests` with `Retry-After` (seconds).
- **Temporary lockout:** after **5 failed logins** for an e-mail within 15 minutes, that e-mail cannot log in for
  **15 minutes**, even with the right password, and the password is not even checked (no Argon2id cost).
- **No user enumeration:** limits and the lockout are keyed by e-mail whether or not an account exists, and the
  lockout answers exactly like a rate limit. Unknown e-mails still run a password hash check, so "unknown e-mail" and
  "wrong password" get the same `401` in about the same time (tested).
- **Lockout as a weapon:** anyone can lock an e-mail by failing on purpose. That is why the lockout is short, ends by
  itself and does not touch the account in the database; the per-IP limit slows down a single attacker doing it.
- **IPv6:** a client counts as its whole `/64` network, since one client usually owns one.
- **Privacy:** Redis keys hold only SHA-256 hashes of e-mails and IPs, never the values.
- **Redis down:** requests are allowed (fail open) so that login keeps working, an error is logged, and the actuator
  health turns `DOWN`. After a failure, Redis is skipped for 5 seconds so requests do not wait for timeouts. The
  Argon2id concurrency limit still caps the load.
- **Client IP:** by default, the TCP remote address. `X-Forwarded-For` is ignored, since any client can forge it.
  **Behind a gateway or load balancer** every client would then share the proxy's address, and the per-IP limits would
  become one global budget. In that deployment set `AUTH_FORWARD_HEADERS_STRATEGY=native` and `AUTH_TRUSTED_PROXIES` to
  a regex of the proxies' addresses (for example `10\.0\.1\.\d+`): Tomcat then takes the client address from
  `X-Forwarded-For`, but only for requests coming from those proxies. Both cases are tested over real HTTP.

## Refresh tokens and sessions
- Opaque, 256 bits from `SecureRandom`; only the **SHA-256 hash** is stored (`refresh_tokens`). Valid for **7 days**
  (`auth.refresh-token.ttl`).
- **Rotation:** every refresh replaces the token, so each refresh token works **once**.
- **Reuse detection:** each login starts a *family* (one session, one device). If a token that was already replaced
  is presented again, someone holds a copy of it. The legitimate client and an attacker cannot be told apart, so the
  **whole family is revoked** and the user must log in again. Other devices are not affected.
- Concurrent refreshes with the same token: the row is locked, so at most one succeeds; the others count as reuse.
  Clients must therefore refresh one request at a time.
- `logout` revokes the session of the token; `logout-all` revokes every session. Access tokens already issued keep
  working until they expire (at most 15 minutes), see the revocation window above.
- Tokens travel in JSON bodies, not cookies, so the API stays free of CSRF (see the security notes). The frontend
  keeps the refresh token out of `localStorage` (planned in M5).
- A locked or disabled account cannot refresh; its session is revoked on the first attempt.

### Signing key
The private key is **never committed** (`*.pem` and `secrets/` are git-ignored) and is never logged. It is read from
a PKCS#8 PEM file given by `AUTH_JWT_PRIVATE_KEY_LOCATION`; in production it will come from AWS Secrets Manager.
Keys under 2048 bits are rejected.

Create a local key (on Windows, run it in **Git Bash**, which includes `openssl`):
```bash
mkdir -p secrets
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 -out secrets/jwt-private.pem
```
and set `AUTH_JWT_PRIVATE_KEY_LOCATION=file:./secrets/jwt-private.pem`.

For a quick local run without a key file, `AUTH_JWT_EPHEMERAL_KEY=true` generates a temporary key in memory (tokens
stop working when the service restarts). It is refused when the `prod` or `production` Spring profile is active.
Without either setting, the service refuses to start.

## E-mail verification tokens
- 32 bytes from `SecureRandom` (256 bits), URL-safe Base64.
- Only the **SHA-256 hash** is stored (`email_verification_tokens`), so a database leak does not reveal usable links.
  A fast hash is enough here because the token is fully random and cannot be guessed.
- Valid for **24 hours** (`auth.verification.token-validity`), **single use**, locked while being used so two
  concurrent requests cannot both use it. Issuing a new one invalidates the previous ones.
- SMTP: `MAIL_STARTTLS=true` is required for any real relay (TLS mandatory, no plain-text fallback). It is off
  by default only because the local Mailpit has no TLS.
- Only `ACTIVE` accounts can log in; an old link never re-activates a `LOCKED` or `DISABLED` account.

## Data model
- **users**: `id` (UUID v7), `email` (unique ignoring case, stored in lower case), `password_hash`,
  `status` (`PENDING_VERIFICATION`, `ACTIVE`, `LOCKED`, `DISABLED`), `created_at`, `updated_at`, `version`
- **user_roles**: `CUSTOMER`, `ORGANIZER`, `ADMIN`
- **email_verification_tokens**: `user_id`, `token_hash` (SHA-256), `expires_at`, `used_at`
- **password_reset_tokens**: `user_id`, `token_hash` (SHA-256), `expires_at`, `used_at`
- **refresh_tokens**: `user_id`, `family_id`, `token_hash` (SHA-256), `expires_at`, `replaced_at`, `revoked_at`

## Security
- Passwords are stored **only as a one-way hash**: Argon2id with the OWASP parameters (19 MiB, 2 iterations,
  parallelism 1, 16-byte salt), behind a `DelegatingPasswordEncoder` (`{argon2id}` prefix) so the algorithm can be
  upgraded later without breaking existing accounts.
- Neither the hash, the password nor the e-mail appear in `toString()` of the entity or of the request, or in logs.
- At most `auth.password-hashing.max-concurrent` Argon2id hashes run at once, so a burst of public requests cannot
  exhaust CPU and memory.
- Every endpoint requires authentication unless it is explicitly public (register, health, info). The API is
  stateless (no cookies or sessions), so CSRF, form login and HTTP Basic are disabled. CSRF attacks rely on the
  browser sending credentials automatically (cookies); bearer tokens are never sent automatically.
- SQL bind parameters are never logged, and PostgreSQL error details (which can contain values) are kept out of exceptions.
- The database password has no default value: it comes only from the `AUTH_DB_PASSWORD` environment variable.
- Hibernate never changes the schema (`ddl-auto: validate`); only Flyway migrations do.
- Only `health` and `info` actuator endpoints are exposed, without details.

## Run locally
With the infrastructure running (`docker compose up -d postgres redis mailpit`, see the [root README](../../README.md)):

```bash
# Linux/macOS: load the variables from .env first
set -a; . ./.env; set +a
./mvnw -pl services/auth-service -am spring-boot:run
```

Also set the JWT key (see [Signing key](#signing-key)), for example `AUTH_JWT_EPHEMERAL_KEY=true` in `.env`.

```powershell
# Windows PowerShell: load the variables from .env first
Get-Content .env | Where-Object { $_ -match '^[A-Z_]+=' } | ForEach-Object { $k, $v = $_ -split '=', 2; Set-Item "env:$k" $v }
.\mvnw -pl services/auth-service -am spring-boot:run
```

Then open http://localhost:8081/actuator/health. E-mails sent by the service appear in Mailpit at
http://localhost:8025 (started by the command above).

## Tests
```bash
./mvnw -pl services/auth-service -am verify
```
- **Unit tests** (`*Test`, JUnit 5 + Mockito) run with Surefire; **integration tests** (`*IT`) run with Failsafe and
  start a real PostgreSQL, Redis and SMTP server (Mailpit) with Testcontainers, so Docker must be running. No mocks
  for the database: migrations, locks, triggers and constraints are tested for real.
- **Coverage:** JaCoCo merges both runs. The build **fails** below 80% of lines or 80% of branches. Report:
  `services/auth-service/target/site/jacoco-merged/index.html` (also uploaded by CI as the `coverage-report`
  artifact, with the totals in the job summary).

Security tests (all through the full HTTP stack unless noted):

| Threat | Test |
| --- | --- |
| Expired, altered (payload or signature), unsigned (`alg: none`), other-key, HS256-with-public-key, wrong issuer or audience token | `BearerTokenSecurityIT` |
| Token in the URL or in a non-Bearer header | `BearerTokenSecurityIT` |
| Wrong role (customer/organizer on admin endpoints) | `BearerTokenSecurityIT`, `AdminUsersIT` |
| Refresh token reuse (theft), concurrent refreshes, expired refresh token | `SessionIT` |
| Deleted, locked or inactive account with a still-valid token | `LoginIT`, `AdminUsersIT` |
| User enumeration (same answer and timing for unknown e-mail) | `LoginIT`, `RegistrationIT`, `PasswordResetIT` |
| Brute force, lockout, spoofed `X-Forwarded-For` | `RateLimitIT`, `TrustedProxyIT`, `UntrustedForwardedHeaderIT` |
| Removing the last admin, two admins racing | `AdminUsersIT` |
| Headers, CORS, oversized bodies, internals in errors, secrets in logs | `HardeningIT`, `ChunkedBodyLimitIT`, `LogMaskerTest` |
| Audit log tampering, sensitive data in audit events | `AuditLogIT` |
