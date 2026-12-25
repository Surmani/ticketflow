# Contributing

## Requirements
- Java 21
- Docker (for the local infrastructure)
- No Maven installation needed: use the wrapper (`./mvnw` on Linux/macOS/WSL, `.\mvnw.cmd` on Windows)

## First-time setup
Enable the Git hooks, which block commits containing secrets (requires [gitleaks](https://github.com/gitleaks/gitleaks#installing)):
```bash
# Windows: winget install --id Gitleaks.Gitleaks   |   macOS: brew install gitleaks
git config core.hooksPath .githooks
```

## Build
```bash
./mvnw verify
```

## Code quality
The build fails when code is not formatted or breaks a Checkstyle rule. Both run in the `validate` phase, so problems show up before compilation.

| Tool | What it checks | How to fix |
|------|----------------|------------|
| [Spotless](https://github.com/diffplug/spotless) + [Palantir Java Format](https://github.com/palantir/palantir-java-format) | Formatting (4-space indentation, 120 columns, import order, unused imports) | `./mvnw spotless:apply` |
| [Checkstyle](https://checkstyle.org/) (`config/checkstyle/checkstyle.xml`) | Naming, star imports, missing braces, likely bugs, `System.out`/`printStackTrace` (use a logger) | Fix the reported line |

Run `./mvnw spotless:apply` before committing.

IntelliJ IDEA users can install the *palantir-java-format* plugin so the IDE formats code the same way as the build.

## Tests
| Type | File name | Runs with | Command |
|------|-----------|-----------|---------|
| Unit | `*Test.java` | Surefire (`test` phase) | `./mvnw test` |
| Integration | `*IT.java` | Failsafe (`integration-test` / `verify` phases) | `./mvnw verify -DskipUnitTests` |

`./mvnw verify` runs both.

## Continuous integration
Every push and every pull request to `main` runs the [CI workflow](.github/workflows/ci.yml): build and code quality checks, unit tests, then integration tests. Test reports are uploaded as an artifact when a step fails.

## Workflow
`main` is protected: nothing is pushed to it directly. Every change goes through a pull request.

1. Pick an issue and create a branch from `main` named `<type>/<issue-number>-<short-description>`:
   ```bash
   git switch main && git pull
   git switch -c feat/12-user-registration
   ```
   Types: `feat`, `fix`, `chore`, `docs`, `ci`, `test`, `refactor`, `security`.
2. Commit, push the branch and open a pull request to `main`. The [PR template](.github/pull_request_template.md)
   includes a checklist; the description must reference the issue (`Closes #12`).
3. Required checks must pass before merging:

   | Check | Workflow |
   |-------|----------|
   | `Build and test` | [CI](.github/workflows/ci.yml) |
   | `Secret scan` | [CI](.github/workflows/ci.yml): gitleaks over the full Git history |
   | `Analyze (java-kotlin)` | [CodeQL](.github/workflows/codeql.yml) |
   | `Pull request conventions` | [PR checks](.github/workflows/pr-checks.yml): branch name and linked issue |
   | `AI review` | [AI review](.github/workflows/ai-review.yml): automated code review following [REVIEW.md](REVIEW.md) |

4. The AI reviewer posts inline comments tagged `🔴 Blocker`, `🟡 Suggestion` or `🔵 Nit`, plus a summary.
   All review conversations must be resolved, and the branch must be up to date with `main`.
5. Merge with **squash**, so each pull request becomes one commit on `main`.

### Protection rules
The protection of `main` is versioned in [`.github/rulesets/main-protection.json`](.github/rulesets/main-protection.json):
no deletion, no force push, linear history, pull request required, squash merge only and the required checks above.
To apply it: *Settings → Rules → Rulesets → New ruleset → Import a ruleset* and select the file.
