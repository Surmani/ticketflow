# Security Policy

## Reporting a vulnerability
Please **do not open a public issue** for security problems.
Report them privately through [GitHub Security Advisories](https://github.com/Surmani/ticketflow/security/advisories/new).

## Automated checks
| Check | What it does |
|-------|--------------|
| CodeQL | Static analysis of the source code for security vulnerabilities (`security-extended` queries), on every PR and weekly |
| Dependabot | Alerts and PRs for vulnerable or outdated dependencies (Maven, GitHub Actions, Docker images) |
| Secret scanning + push protection | GitHub blocks pushes that contain known secret formats (API keys, tokens) |
| gitleaks (pre-commit hook) | Blocks a local commit when the staged changes contain a secret |
| gitleaks (CI `Secret scan`) | Scans the full Git history on every push and pull request; required to merge |
| AI review | Flags secrets and sensitive data in every pull request ([REVIEW.md](REVIEW.md)) |

## How secrets are handled
This repository is public. No real credentials, keys or tokens are ever committed.

| Where | What is stored there |
|-------|----------------------|
| `.env` (local, git-ignored) | Local development passwords |
| `.env.example` (committed) | Placeholders only (`change-me`) |
| GitHub Actions secrets | CI credentials (for example the AI review token) |
| AWS Secrets Manager *(planned)* | Production secrets |

AWS deployments will authenticate from GitHub Actions through OIDC, so no AWS access keys exist in GitHub.

`.gitignore` excludes `.env` files, private keys, certificates, keystores, cloud credential files and Terraform state.

### If a secret is ever committed
1. **Revoke or rotate it immediately** at the provider. Deleting the commit is not enough: the secret
   must be considered compromised as soon as it was pushed.
2. Remove it from the code and move it to `.env` or a secret manager.
3. Only then clean the history, if needed.

### False positives
A finding that is confirmed **not** to be a secret can be added to `.gitleaksignore` by its fingerprint,
with a comment explaining why.
