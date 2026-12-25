# Changelog

## [0.1.1](https://github.com/Surmani/ticketflow/compare/v0.1.0...v0.1.1) (2026-12-25)


### Build

* **deps:** bump the maven-minor-and-patch group across 1 directory with 2 updates ([#61](https://github.com/Surmani/ticketflow/issues/61)) ([968e49c](https://github.com/Surmani/ticketflow/commit/968e49c28a2ed79fea984da04057c72d02f8b6a8))


### Continuous Integration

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
