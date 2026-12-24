# 0002. Maven multi-module monorepo

- **Status:** Accepted
- **Date:** 2026-12-24

## Context
The system has several services, a shared module, frontends and infrastructure code, all
developed by a small team. Changes often touch more than one service at once.

## Decision
Keep everything in a single repository, with a Maven multi-module build:
a parent POM (Java 21, Spring Boot BOM, shared plugin versions and quality gates) and one module per service.

## Consequences
- One `./mvnw verify` builds and tests everything; one CI pipeline guards every change.
- Shared configuration (formatting, Checkstyle, test setup) is defined once in the parent POM.
- Cross-service changes land in a single, atomic pull request.
- Services must stay decoupled by discipline: they share only the `common` module, never each other's code.

## Alternatives considered
- **One repository per service:** stronger isolation, but duplicated build configuration and
  coordinated multi-repository changes. Better suited to many independent teams.
- **Gradle:** equally capable; Maven was chosen for its wide adoption in enterprise Java.
