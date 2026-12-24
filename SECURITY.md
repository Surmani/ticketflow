# Security Policy

## Reporting a vulnerability
Please **do not open a public issue** for security problems.
Report them privately through [GitHub Security Advisories](https://github.com/Surmani/ticketflow/security/advisories/new).

## Automated checks
| Check | What it does |
|-------|--------------|
| CodeQL | Static analysis of the source code for security vulnerabilities (`security-extended` queries), on every PR and weekly |
| Dependabot | Alerts and PRs for vulnerable or outdated dependencies (Maven, GitHub Actions, Docker images) |
| Secret scanning + push protection | Blocks pushes that contain known secret formats (API keys, tokens) |

## Secrets
This repository is public. No real credentials, keys or tokens are ever committed.
Local development uses a git-ignored `.env` file; `.env.example` contains placeholders only.
