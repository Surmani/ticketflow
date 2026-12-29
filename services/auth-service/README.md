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

**Password policy** (NIST SP 800-63B): 12 to 128 characters, and not in a list of about 47,000 common and breached
passwords ([source](src/main/resources/security/README.md)). No composition rules such as "one symbol".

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
