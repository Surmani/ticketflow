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
With the infrastructure running (`docker compose up -d postgres`, see the [root README](../../README.md)):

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
http://localhost:8025 (start it with `docker compose up -d postgres mailpit`).

## Tests
```bash
./mvnw -pl services/auth-service -am verify
```
Integration tests (`*IT`) start a real PostgreSQL and a real SMTP server (Mailpit) with Testcontainers, so Docker
must be running.
