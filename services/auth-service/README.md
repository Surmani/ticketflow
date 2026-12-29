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

**Password policy** (NIST SP 800-63B): 12 to 128 characters, and not in a list of about 47,000 common and breached
passwords ([source](src/main/resources/security/README.md)). No composition rules such as "one symbol".

## Data model
- **users**: `id` (UUID v7), `email` (unique ignoring case, stored in lower case), `password_hash`,
  `status` (`PENDING_VERIFICATION`, `ACTIVE`, `LOCKED`, `DISABLED`), `created_at`, `updated_at`, `version`
- **user_roles**: `CUSTOMER`, `ORGANIZER`, `ADMIN`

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

Then open http://localhost:8081/actuator/health.

## Tests
```bash
./mvnw -pl services/auth-service -am verify
```
Integration tests (`*IT`) start a real PostgreSQL with Testcontainers, so Docker must be running.
