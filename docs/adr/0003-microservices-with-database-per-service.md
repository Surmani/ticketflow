# 0003. Microservices with database per service

- **Status:** Accepted
- **Date:** 2026-12-24

## Context
The domain has clear boundaries (authentication, catalog, orders, payments, notifications) with
different load profiles: catalog browsing is read-heavy, while seat reservation and payments need
strong consistency.

## Decision
Split the system into services along these boundaries. Each service owns its data in a separate
PostgreSQL database with its own database user. No service reads another service's database;
data is shared only through APIs and events.

## Consequences
- Services can be scaled, deployed and changed independently.
- A compromised service credential cannot reach the other services' data.
- Queries across services are not possible with SQL joins; data needed by several services is
  propagated through events (eventual consistency).
- More operational complexity than a monolith: more deployments, distributed tracing and
  failure handling are required.

## Alternatives considered
- **Modular monolith:** simpler to operate and a valid choice for a small product. Microservices
  were chosen because demonstrating distributed-systems patterns is a goal of this project.
- **Shared database:** simpler queries, but couples every service to one schema and one credential.
