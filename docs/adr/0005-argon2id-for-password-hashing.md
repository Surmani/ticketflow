# 0005. Argon2id for password hashing

- **Status:** Accepted
- **Date:** 2026-12-24

## Context
Stored passwords must remain safe even if the database is leaked. Fast hash functions
(MD5, SHA-256) can be brute-forced at billions of guesses per second on GPUs.

## Decision
Hash passwords with **Argon2id**, the algorithm recommended first by the OWASP Password Storage
Cheat Sheet, using Spring Security's `Argon2PasswordEncoder` behind a `DelegatingPasswordEncoder`.
Passwords are never stored, logged or returned in plain text.

## Consequences
- Argon2id is memory-hard, which makes GPU and ASIC brute-force attacks expensive.
- `DelegatingPasswordEncoder` stores the algorithm id with each hash (`{argon2}...`), so the
  algorithm or its parameters can be upgraded later and old hashes re-encoded on the next login.
- Hashing is deliberately slow and memory-intensive; parameters must be tuned so that login stays
  fast enough while remaining costly for attackers.

## Alternatives considered
- **bcrypt:** still acceptable and widely used, but not memory-hard and limited to 72-byte inputs.
- **PBKDF2:** required in some compliance contexts (FIPS), but weaker against GPU attacks.
