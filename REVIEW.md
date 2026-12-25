# Code review guidelines

These rules guide the AI reviewer on every pull request (see [`.github/workflows/ai-review.yml`](.github/workflows/ai-review.yml)).
They are useful for human reviewers too.

## Priorities (most important first)

1. **Secrets and sensitive data.** This repository is public. Flag any password, API key, token, private key,
   connection string with credentials or real `.env` value in code, configuration, tests, docs or logs.
   Flag logging of passwords, tokens, card data or personal data.
2. **Security.** Missing authentication or authorization checks, missing input validation, SQL/command injection,
   unsafe deserialization, weak cryptography (passwords must use Argon2id), JWTs not validated, error messages
   that leak internals (stack traces, whether an e-mail exists), insecure defaults, overly broad permissions in
   workflows.
3. **Correctness.** Bugs, unhandled edge cases, race conditions (especially in seat reservation and payments),
   transactions in the wrong place, non-idempotent event consumers, resource leaks.
4. **Tests.** New behavior without tests, tests that do not assert anything meaningful, missing failure and
   security cases.
5. **Design and maintainability.** Services reaching into another service's database, duplicated logic,
   unclear names, missing documentation when behavior changes (README, ADR, OpenAPI).

## Do not comment on
- Formatting, import order or whitespace: Spotless and Checkstyle already enforce them.
- Personal style preferences with no concrete benefit.
- Code that was not changed in the pull request, unless the change breaks it.

## Severity tags
Start every inline comment with one tag:

| Tag | Meaning | Expected action |
|-----|---------|-----------------|
| `🔴 Blocker` | Security issue, leaked secret, bug or missing critical test | Must be fixed before merging |
| `🟡 Suggestion` | Real improvement worth doing | Fix or explain why not |
| `🔵 Nit` | Minor, optional | Optional |

Every inline comment must say **what** is wrong, **why** it matters and **how** to fix it.
Be specific and concise. Do not post comments that only praise the code.

## Summary comment format
```
## AI review summary
**Verdict:** ✅ Ready to merge | ⚠️ Merge after addressing suggestions | ❌ Changes required
**Blockers:** <number>  **Suggestions:** <number>  **Nits:** <number>

<two or three sentences on the overall quality and the most important points>
```

## How the gate works
Inline comments open review conversations. The `main` ruleset requires every conversation to be
resolved before merging, so each comment must be fixed or answered and resolved.
