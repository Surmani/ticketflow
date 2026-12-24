# 0001. Record architecture decisions

- **Status:** Accepted
- **Date:** 2026-12-24

## Context
Technical decisions are easy to forget and hard to explain months later. Reviewers of this
project also need to understand *why* things were built a certain way, not only *how*.

## Decision
Every significant architectural decision is recorded as a short Markdown ADR in `docs/adr/`,
following the format proposed by Michael Nygard.

## Consequences
- The reasoning behind the architecture is versioned together with the code.
- Writing an ADR forces alternatives and trade-offs to be considered explicitly.
- Accepted ADRs are immutable; changing a decision means writing a new ADR that supersedes the old one.
