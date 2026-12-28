# auth-service

User accounts, authentication and authorization for TicketFlow.

| | |
|---|---|
| Port | `8081` (`AUTH_SERVICE_PORT`) |
| Database | `auth_db` (PostgreSQL), user `auth_service` |
| Schema | Managed by Flyway: [`db/migration`](src/main/resources/db/migration) |
| Health | `GET /actuator/health` |

## Data model
- **users**: `id` (UUID v7), `email` (unique ignoring case, stored in lower case), `password_hash`,
  `status` (`PENDING_VERIFICATION`, `ACTIVE`, `LOCKED`, `DISABLED`), `created_at`, `updated_at`, `version`
- **user_roles**: `CUSTOMER`, `ORGANIZER`, `ADMIN`

## Security
- Passwords are stored **only as a one-way hash** (Argon2id, from #12). The hash is never returned by
  `User.toString()`, which also leaves out the e-mail.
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
