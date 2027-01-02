# TicketFlow

[![CI](https://github.com/Surmani/ticketflow/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Surmani/ticketflow/actions/workflows/ci.yml)
[![CodeQL](https://github.com/Surmani/ticketflow/actions/workflows/codeql.yml/badge.svg?branch=main)](https://github.com/Surmani/ticketflow/actions/workflows/codeql.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot-4-6DB33F)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

**TicketFlow** is an event ticketing platform built with **Java 21** and **Spring Boot** microservices.
Customers browse events, pick seats, pay by card or Pix and receive a signed ticket with a QR code.

The project is a showcase of production-grade backend practices: security by default, event-driven
microservices, real concurrency control, automated testing and a complete CI/CD pipeline.

> **Status:** in active development, built incrementally through [milestones](https://github.com/Surmani/ticketflow/milestones).
> Items marked *(planned)* below are not implemented yet.

---

## Highlights

- **Security by default:** Argon2id password hashing, RS256-signed JWTs with refresh-token rotation,
  brute-force protection, RBAC, signed payment webhooks, and no secrets in the repository *(planned, Milestone 2)*
- **Seat reservation under concurrency:** a distributed lock plus optimistic locking guarantee that two
  customers never buy the same seat, proven by a test with 100 concurrent virtual threads *(planned)*
- **Event-driven microservices:** Kafka with the transactional outbox pattern *(planned)*
- **AI assistant:** natural-language event search with Spring AI *(planned)*
- **Quality gates on every push:** formatting, static analysis, unit and integration tests with a JaCoCo coverage
  gate (80%), CodeQL and dependency scanning

## Architecture

```mermaid
flowchart LR
    web["Angular app"] --> gw
    admin["React admin"] --> gw
    gw["API Gateway<br/>JWT validation · rate limiting"]

    gw --> auth["auth-service"]
    gw --> event["event-service"]
    gw --> order["order-service"]
    gw --> payment["payment-service"]
    gw --> ai["ai-service"]

    auth --- authdb[("auth_db")]
    event --- eventdb[("event_db")]
    order --- orderdb[("order_db")]
    payment --- paymentdb[("payment_db")]

    event --- redis[("Redis<br/>cache · locks")]
    order --- redis

    order -- "OrderCreated" --> kafka{{"Kafka"}}
    payment -- "PaymentConfirmed" --> kafka
    kafka --> notification["notification-service"]
    kafka --> order
    ai -. "search" .-> event
```

Each service owns its database (database-per-service) and services talk asynchronously through Kafka.
See the [Architecture Decision Records](docs/adr/) for the reasoning behind each choice.

## Tech stack

| Area | Technologies |
|------|--------------|
| Backend | Java 21, Spring Boot 4, Spring Security, Spring Cloud Gateway, Spring AI |
| Data | PostgreSQL 18, Flyway, Redis 8 |
| Messaging | Apache Kafka 4 (KRaft) |
| Frontend | Angular 21, React *(planned)* |
| Testing | JUnit 5, Mockito, Testcontainers, Playwright, JaCoCo |
| Quality & security | Spotless, Checkstyle, CodeQL, Dependabot, secret scanning |
| DevOps | Docker, GitHub Actions, Kubernetes, Terraform, AWS *(planned)* |

## Getting started

**Requirements:** Java 21 and Docker. No Maven installation needed: the project uses the Maven Wrapper.

```bash
git clone https://github.com/Surmani/ticketflow.git
cd ticketflow

# 1. Create your local environment file and replace every "change-me" value
cp .env.example .env

# 2. Start PostgreSQL, Redis, Kafka and Mailpit
docker compose up -d

# 3. Build and run all checks and tests
./mvnw verify
```

On Windows, use `Copy-Item .env.example .env` and `.\mvnw.cmd verify` in PowerShell, or work inside WSL 2.

| Local service | Address |
|---------------|---------|
| PostgreSQL | `localhost:5432` |
| Redis | `localhost:6379` |
| Kafka | `localhost:9092` |
| Mailpit (test e-mails) | http://localhost:8025 |

More details in [infra/README.md](infra/README.md).

## Project structure

```
ticketflow/
├── common/          Shared code used by the services: security headers, CORS, token roles, error responses,
│                    request size limit and log masking
├── services/        Spring Boot microservices (auth-service, event-service)
├── frontend/        Angular app and React admin panel
├── infra/           Docker Compose resources, Kubernetes and Terraform
├── config/          Checkstyle rules
├── docs/            Documentation and Architecture Decision Records
└── .github/         CI, CodeQL and Dependabot configuration
```

## Roadmap

| Milestone | Scope | Release |
|-----------|-------|---------|
| [M1 – Foundation](https://github.com/Surmani/ticketflow/milestone/1) | Monorepo, local infrastructure, CI, security scanning, branch protection, AI code review | v0.1.0 |
| [M2 – Authentication & Security](https://github.com/Surmani/ticketflow/milestone/2) | auth-service: Argon2id, JWT RS256, refresh token rotation, RBAC | v0.2.0 |
| [M3 – Event Catalog](https://github.com/Surmani/ticketflow/milestone/3) | Events, venues and seat maps with Redis cache | v0.3.0 |
| [M4 – Orders, Payments & Messaging](https://github.com/Surmani/ticketflow/milestone/4) | Seat reservation, card/Pix payments, Kafka, notifications | v0.4.0 |
| [M5 – API Gateway & Angular](https://github.com/Surmani/ticketflow/milestone/5) | Gateway and customer app with E2E tests | v1.0.0 |
| [M6 – AI Assistant](https://github.com/Surmani/ticketflow/milestone/6) | Natural-language event search | v1.1.0 |
| [M7 – Containers, Kubernetes & AWS](https://github.com/Surmani/ticketflow/milestone/7) | Kubernetes, Terraform, continuous deployment | v1.2.0 |
| [M8 – React Admin](https://github.com/Surmani/ticketflow/milestone/8) | Admin panel | v1.3.0 |

## Documentation

- [Contributing](CONTRIBUTING.md): build, formatting, tests and CI
- [Security policy](SECURITY.md): how to report vulnerabilities and how secrets are handled
- [Architecture Decision Records](docs/adr/)

## License

[MIT](LICENSE)
