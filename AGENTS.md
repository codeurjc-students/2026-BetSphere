# BetSphere

Read [the development guide](docs/development-guide.md) for the architecture and [the testing guide](docs/testing-structure.md) for test entry points. Use [detailed functionalities](docs/detailed-functionalities.md) to check existing behavior and the issue for the intended change.

- Use English for GitHub issues and pull requests. Start new feature branches with `feat/`, fixes with `fix/`, documentation with `docs/`, test-only changes with `test/` and maintenance with `chore/`. Keep the name of branches already in use.
- Use `$betsphere-issue` to prepare or start tracked work and `$betsphere-pr` to prepare or publish a pull request.
- Use `$betsphere-design` for interface changes and `$betsphere-verification` to select and record relevant checks. Report local checks separately from Full CI on the PR commit.
- Choose reviewers by the changed behavior when agent delegation is available and authorized. Use `spring_architecture` for Spring, REST and data boundaries, `security_review` for trust boundaries, `infrastructure_review` for delivery and deployment, and `frontend_review` for UI and accessibility.
