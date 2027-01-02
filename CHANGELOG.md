# Changelog

## [0.3.0](https://github.com/Surmani/ticketflow/compare/v0.2.0...v0.3.0) (2027-01-02)


### Features

* **event:** create event-service with JWT resource server ([#78](https://github.com/Surmani/ticketflow/issues/78)) ([2dc8a52](https://github.com/Surmani/ticketflow/commit/2dc8a52beb3e8c2a6d3aac81f4d585a72667cc35))

## [0.2.0](https://github.com/Surmani/ticketflow/compare/v0.1.0...v0.2.0) (2026-12-31)


### Features

* **auth:** create auth-service with user model ([#63](https://github.com/Surmani/ticketflow/issues/63)) ([0a019f7](https://github.com/Surmani/ticketflow/commit/0a019f790407b272a5a1c877623d4658b093005a))
* **auth:** e-mail verification with single-use hashed tokens ([#66](https://github.com/Surmani/ticketflow/issues/66)) ([420c06e](https://github.com/Surmani/ticketflow/commit/420c06ee00ae6de37c9ee740062e22776d48334f))
* **auth:** login with RS256-signed JWT access tokens ([#67](https://github.com/Surmani/ticketflow/issues/67)) ([a1db578](https://github.com/Surmani/ticketflow/commit/a1db578b6dd75986896300131e9e3dd63204186c))
* **auth:** password reset by e-mail that ends every session ([#70](https://github.com/Surmani/ticketflow/issues/70)) ([ee02245](https://github.com/Surmani/ticketflow/commit/ee022458be76c5084f24877e19918e7862fc1088))
* **auth:** rate limiting and temporary lockout against brute force ([#69](https://github.com/Surmani/ticketflow/issues/69)) ([d9c16ad](https://github.com/Surmani/ticketflow/commit/d9c16adbcadb9769d72396a5b1463d568c66f26c))
* **auth:** refresh tokens with rotation, reuse detection and logout ([#68](https://github.com/Surmani/ticketflow/issues/68)) ([dd5bb6e](https://github.com/Surmani/ticketflow/commit/dd5bb6ebb9518f52b2a4dad885a617b3071e2f62))
* **auth:** role-based access control and admin user management ([#71](https://github.com/Surmani/ticketflow/issues/71)) ([ccae27f](https://github.com/Surmani/ticketflow/commit/ccae27f69330d98c886cfbc5d734a3e4f9a7adcc))
* **auth:** security audit log ([#73](https://github.com/Surmani/ticketflow/issues/73)) ([20bbfcd](https://github.com/Surmani/ticketflow/commit/20bbfcdccf713fa6b3fc22eb487713598a49f3b5))
* **auth:** security headers, strict CORS, safe errors and log masking ([#72](https://github.com/Surmani/ticketflow/issues/72)) ([fea749c](https://github.com/Surmani/ticketflow/commit/fea749c5f43270f6ef0d756fc1ff5bc685fe83da))
* **auth:** user registration with Argon2id password hashing ([#65](https://github.com/Surmani/ticketflow/issues/65)) ([69ee735](https://github.com/Surmani/ticketflow/commit/69ee7359011f2186ad02f4d0338d81863ea47dd8))


### Tests

* **auth:** bearer token attack tests and an 80% coverage gate ([#74](https://github.com/Surmani/ticketflow/issues/74)) ([59099a4](https://github.com/Surmani/ticketflow/commit/59099a40cdcd9edb1b8d2030bb97d1d0310907b5))


### Documentation

* describe how release-please bumps versions for every commit type ([#64](https://github.com/Surmani/ticketflow/issues/64)) ([83d5b28](https://github.com/Surmani/ticketflow/commit/83d5b28bbd0b78cea718f253d0ec4f59c8329e15)), refs [#10](https://github.com/Surmani/ticketflow/issues/10)


### Build

* **deps:** bump the maven-minor-and-patch group across 1 directory with 2 updates ([#61](https://github.com/Surmani/ticketflow/issues/61)) ([968e49c](https://github.com/Surmani/ticketflow/commit/968e49c28a2ed79fea984da04057c72d02f8b6a8))


### Continuous Integration

* bump the auth-service parent version in releases ([#77](https://github.com/Surmani/ticketflow/issues/77)) ([82bfe1f](https://github.com/Surmani/ticketflow/commit/82bfe1fb8cbb918ef9919eae79bcb1d0d20ae133))
* **deps:** Bump the github-actions group across 1 directory with 3 updates ([#57](https://github.com/Surmani/ticketflow/issues/57)) ([cdfb721](https://github.com/Surmani/ticketflow/commit/cdfb721ceda5c980adbeea022be9a8fdc624b928))


### Chores

* remove release-as now that v0.1.0 is released ([#60](https://github.com/Surmani/ticketflow/issues/60)) ([342e087](https://github.com/Surmani/ticketflow/commit/342e087baf886e9a5625d4beaabc365e48484b6c)), refs [#10](https://github.com/Surmani/ticketflow/issues/10)

## 0.1.0 (2026-12-25)


### Security

* block secret leaks with gitleaks in pre-commit and CI ([#56](https://github.com/Surmani/ticketflow/issues/56)) ([823de63](https://github.com/Surmani/ticketflow/commit/823de63819dd6a772244ace2b454783cd2c6de71))


### Documentation

* add project README, architecture diagram and ADRs ([7feb98e](https://github.com/Surmani/ticketflow/commit/7feb98e2f6c9ee81287de518ad400799e9750f52)), refs [#6](https://github.com/Surmani/ticketflow/issues/6)


### Continuous Integration

* add AI code review on pull requests ([#55](https://github.com/Surmani/ticketflow/issues/55)) ([1d247a0](https://github.com/Surmani/ticketflow/commit/1d247a07f678ec07c4999f0f86a44ff7a3ac659a)), refs [#8](https://github.com/Surmani/ticketflow/issues/8)
* add Conventional Commits check and automated releases ([#58](https://github.com/Surmani/ticketflow/issues/58)) ([7581ad9](https://github.com/Surmani/ticketflow/commit/7581ad9d42925e5c15b0287f9c8bb03c4f8aa8fd))
* add GitHub Actions pipeline with unit and integration test stages ([3f2eb0d](https://github.com/Surmani/ticketflow/commit/3f2eb0d4485a17e221d71a045993bcc0c928233d)), refs [#4](https://github.com/Surmani/ticketflow/issues/4)
* add security scanning with CodeQL and Dependabot ([2197389](https://github.com/Surmani/ticketflow/commit/21973894d5dd4140fd34174699966f9bf6136e5d)), refs [#5](https://github.com/Surmani/ticketflow/issues/5)
* ignore PostgreSQL major upgrades in Dependabot ([8349631](https://github.com/Surmani/ticketflow/commit/8349631bdcf5eb14ca5bdde84a036a7e6c589710)), refs [#5](https://github.com/Surmani/ticketflow/issues/5)
* skip CodeQL analysis until there is analyzable code ([d85f420](https://github.com/Surmani/ticketflow/commit/d85f4209c7eac42d8f58272f077a3b8af93d5aa4)), refs [#5](https://github.com/Surmani/ticketflow/issues/5)
* use CodeQL build-mode none for Java ([5d70804](https://github.com/Surmani/ticketflow/commit/5d70804a1467745da9b751b6cfa5266ac57a6232)), refs [#5](https://github.com/Surmani/ticketflow/issues/5)


### Chores

* add branch strategy, PR template and main protection ruleset ([30b8035](https://github.com/Surmani/ticketflow/commit/30b8035d2774b22140800300f8d90dd62e5042ee)), refs [#7](https://github.com/Surmani/ticketflow/issues/7)
* add code quality tooling with Spotless and Checkstyle ([2e8317d](https://github.com/Surmani/ticketflow/commit/2e8317d8115801a0cda301ad4174adab4dac7244)), refs [#3](https://github.com/Surmani/ticketflow/issues/3)
* add local infrastructure with Docker Compose ([7ef00e6](https://github.com/Surmani/ticketflow/commit/7ef00e6176c269db29eea4555f76f36fa46fe16c)), refs [#2](https://github.com/Surmani/ticketflow/issues/2)
* set up Maven multi-module monorepo structure ([9a356cb](https://github.com/Surmani/ticketflow/commit/9a356cbe55f5ed407e641aa82c9b9cfe5c179c59)), refs [#1](https://github.com/Surmani/ticketflow/issues/1)
