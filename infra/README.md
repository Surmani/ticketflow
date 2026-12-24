# Infrastructure

Docker Compose, Kubernetes manifests and Terraform (AWS).

## Local development

The `docker-compose.yml` in the repository root starts everything the services need:

| Service    | Purpose                                   | Address (host)          |
|------------|-------------------------------------------|-------------------------|
| PostgreSQL | One database and one user per service     | `localhost:5432`        |
| Redis      | Cache and distributed locks               | `localhost:6379`        |
| Kafka      | Event streaming (KRaft, no ZooKeeper)     | `localhost:9092`        |
| Mailpit    | Fake SMTP server + web UI for test e-mails | SMTP `localhost:1025`, UI http://localhost:8025 |

Services running inside Docker reach Kafka at `kafka:29092`.

```bash
cp .env.example .env      # then replace every "change-me" value
docker compose up -d
docker compose ps         # all services should be "healthy"
```

Stop with `docker compose down`. Add `-v` to also delete the data volumes (the service databases are recreated on the next start).

### Security notes
- Every port is bound to `127.0.0.1`, so nothing is reachable from the local network.
- Credentials live only in `.env`, which is git-ignored. Compose refuses to start if a required variable is missing.
- Each service gets its own database user, which cannot connect to the other services' databases.
- Postgres uses `scram-sha-256` password authentication; Redis requires a password.
