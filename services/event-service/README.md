# event-service

The TicketFlow event catalog: events and venues, what the public can browse and what admins manage. Seat maps and
caching arrive in the next issues of milestone M3.

| | |
|---|---|
| Port | `8082` (`EVENT_SERVICE_PORT`) |
| Database | `event_db` (PostgreSQL), user `event_service` |
| Schema | Managed by Flyway: [`db/migration`](src/main/resources/db/migration) |
| Health | `GET /actuator/health` |

## API
All routes are under `/api/v1` (the version is in the path, so a future `/api/v2` can live next to it).

**Public** (no token needed):

| Method | Path | Description |
|---|---|---|
| `GET` | `/events` | Upcoming published events. Filters: `category`, `city` (ignores case), `from`, `to` (ISO-8601). `sort=startsAt\|name[,asc\|desc]` |
| `GET` | `/events/{id}` | A published event; drafts, cancelled and unknown ids all get `404` |
| `GET` | `/venues` | Venues. Filter: `city`. `sort=name\|city\|capacity[,asc\|desc]` |
| `GET` | `/venues/{id}` | A venue |

Lists are paged with `page` (from 0) and `size` (1–100, default 20). Without `from`, the event list starts now, so past
events only appear when asked for. Only the listed sort properties are accepted, and `id` is always the last sort
key, so pages stay stable.

**Admins only** (`ADMIN` role):

| Method | Path | Description |
|---|---|---|
| `GET` | `/admin/events` | Events in any status, same filters plus `status`; also sorts by `createdAt`, `updatedAt` |
| `POST` | `/admin/events` | Create an event (as a draft) at an existing venue |
| `GET` / `PUT` | `/admin/events/{id}` | Read with its `ETag` / update (`If-Match`) |
| `POST` | `/admin/events/{id}/publish` | Draft → published, only before it starts (`If-Match`) |
| `POST` | `/admin/events/{id}/cancel` | Draft or published → cancelled, final (`If-Match`) |
| `DELETE` | `/admin/events/{id}` | Only drafts (`If-Match`); a published event is cancelled instead, keeping its history |
| `POST` | `/admin/venues` | Create a venue; names are unique per city, ignoring case |
| `GET` / `PUT` | `/admin/venues/{id}` | Read with its `ETag` / update (`If-Match`) |
| `DELETE` | `/admin/venues/{id}` | Only while no event (in any status) takes place there (`If-Match`) |

**Concurrent edits:** every admin response carries the version as an `ETag` (for example `"3"`). Every change to an
existing resource (update, publish, cancel, delete) must send it back in `If-Match`: without it the answer is `428`,
and if someone changed the resource in the meantime it is `412`. Nobody silently overwrites someone else's change, or
cancels or deletes an event they have not seen in its current state. Two deliberate choices: `If-Match: *` is
answered `428` (it would skip the version check), and a weak ETag (`W/"3"`) gets `412`, as changes use the strong
comparison of RFC 9110.

**Errors** are RFC 9457 problem responses with fixed texts, never internals: `400` invalid input (including control
characters in text, which could forge log lines), `404`, `409` a rule refused the change (for example publishing a
cancelled event), `412`/`428` as above, `422` unknown venue.

Every other route needs a valid access token, so a new endpoint is protected until it is explicitly opened.

### OpenAPI / Swagger
With `EVENT_API_DOCS_ENABLED=true` the OpenAPI description is served at `/v3/api-docs` and Swagger UI at
http://localhost:8082/swagger-ui.html. Use **Authorize** with an access token from the auth-service to try the admin
routes. Docs are off by default, so a deployment does not publish its API map unless asked to. The docs pages get
their own Content-Security-Policy, which allows only Swagger UI's own scripts and styles; the API keeps its strict
one.

## How tokens are checked
The event-service never issues tokens and never sees a private key. It checks the auth-service's access tokens with
the public keys published at `EVENT_JWT_JWK_SET_URI` (default `http://localhost:8081/.well-known/jwks.json`).

- **Only RS256**, with a valid signature, expiry (60 s clock skew), issuer (`EVENT_JWT_ISSUER`, must equal the
  auth-service's `AUTH_JWT_ISSUER`) and audience `ticketflow`. Unsigned tokens, tokens signed with HMAC using the public
  key (algorithm confusion), other keys and altered tokens get `401` with `invalid_token`.
- **Roles** come from the `roles` claim: `/api/v1/admin/**` needs `ADMIN`, checked by URL and again with
  `@PreAuthorize` on the controller and service (defense in depth).
- **Key rotation needs no restart:** keys are cached for 5 minutes and fetched again when a token names an unknown key
  id.
- **No flooding through this service:** fetches are at least `jwks-min-refresh-interval` (30 s) apart, with at most 2
  per interval. Tokens with made-up key ids are answered with `401` from the cache, without calling the auth-service.
  A consequence for rotations: a brand-new key is picked up at most 30 s after the previous fetch. The auth-service
  should publish a new key in its JWKS before it starts signing with it, so no valid token is ever refused.
- **Bounded JWKS calls:** 3 s timeouts and a 64 KB response limit.
- **The auth-service being down is not a reason to fail:** the service starts without it (keys are fetched on first
  use), the public catalog keeps working, and tokens signed with a cached key are still accepted while the cache is
  valid. When a token
  cannot be checked because the keys are unreachable, the answer is `503` with `Retry-After: 5`, within the
  `jwks-timeout` (3 s), not `401`: the token may be valid, and the client must not drop its session.
- A token sent to a **public** endpoint is still checked: a bad token is an error, not an anonymous request.

## Shared protections
From the `common` module, the same as the auth-service:
- strict security headers (CSP `default-src 'none'`, `X-Frame-Options: DENY`, `nosniff`, `no-referrer`, HSTS on HTTPS);
- CORS for the exact origins in `EVENT_CORS_ALLOWED_ORIGINS`;
- bodies over 16 KB get `413` before parsing, headers over 16 KB are refused;
- log masking for passwords, tokens, cards and e-mails.

## Run locally
With the infrastructure and the auth-service running (see the [auth-service README](../auth-service/README.md)):

```bash
# Linux/macOS: load the variables from .env first
set -a; . ./.env; set +a
./mvnw -pl services/event-service -am spring-boot:run
```

```powershell
# Windows PowerShell: load the variables from .env first
Get-Content .env | Where-Object { $_ -match '^[A-Z_]+=' } | ForEach-Object { $k, $v = $_ -split '=', 2; Set-Item "env:$k" $v }
.\mvnw -pl services/event-service -am spring-boot:run
```

Then `GET http://localhost:8082/api/v1/events`. For the admin route, log in on the auth-service and send the access
token as `Authorization: Bearer <token>`.

## Tests
```bash
./mvnw -pl services/event-service -am verify
```
Integration tests start a real PostgreSQL with Testcontainers (Docker must be running) and a stand-in auth-service:
a local HTTP server that publishes a JWKS and signs tokens with RSA keys generated in memory, so no key is ever stored.
They cover the public catalog, admin access, forged and expired tokens, key rotation and a hung auth-service. JaCoCo
fails the build below 80% of lines or branches.
