---
name: betsphere-verification
description: Select, run and record BetSphere checks for changed behavior and issue acceptance criteria across the backend, frontend and GitHub Actions.
---

# BetSphere verification

Use the issue's acceptance criteria, the changed entry points and [the testing guide](../../../docs/testing-structure.md). Check [Full CI](../../../.github/workflows/full-ci.yml) for the actual pipeline.

- Use Vitest for client behavior and JUnit for backend rules. Add integration coverage when persistence, transactions or client/server compatibility are the risk. Use REST Assured for HTTP contracts and access control and Selenium for complete user journeys. Reuse the matching suite and cover regressions the current assertions would miss.
- When needed, run `npm.cmd run test:coverage` and `npm.cmd run build` from `frontend`. Run `.\mvnw.cmd clean verify` from `backend` for the complete backend check on Windows with Docker running and frontend dependencies installed. On Linux refer to the Full CI workflow for browser setup and commands.
- Record the command and observed result, including setup blockers and what remains pending. Coverage checks and Full CI require evidence from their own runs. For documentation or configuration only, verify the affected files, links and syntax and state which application checks were applicable.
