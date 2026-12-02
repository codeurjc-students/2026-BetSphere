---
name: betsphere-issue
description: Draft BetSphere GitHub issues in the project format, or publish them and create linked development branches when asked to start work.
---

# BetSphere issues

Use the [GitHub issue template](../../../.github/ISSUE_TEMPLATE/task.md) for all issues. Draft in English. Use titles such as `[P4-XX] Feature: Short outcome`, replacing `P4-XX` only with an assigned or verified phase identifier. The phase identifier and GitHub issue number serve different purposes. If the phase identifier is unknown, leave it out and use the GitHub issue number for the branch. Write observable acceptance criteria and planned verification with prerequisites and expected results. Include verified dependency numbers when available.

## Draft or start

- For a draft, return the title and Markdown body. For publication, verify the repository from the checkout and use an authenticated GitHub connector, CLI or web UI. For a request to start work from an existing issue, reuse that issue.
- Before creating an issue, search for its phase identifier when known, then look for the same scope in the current repository. Reuse an unambiguous match. For GitHub CLI, create using `gh issue create --repo OWNER/REPO --title TITLE --body-file BODY_FILE`. If the result is uncertain, check for the issue before retrying.
- When publishing an issue or starting an existing issue, create its linked branch in the same repository from `main`. Skip branch creation when the request is limited to filing backlog items or explicitly requests issue publication only. Use `feat/` for features, `fix/` for fixes, `docs/` for documentation, `test/` for test-only work, and `chore/` for maintenance. Use a lowercase slug with hyphens, for example `feat/p4-xx-short-outcome` with the actual phase identifier or `feat/issue-123-short-outcome` with the actual GitHub issue number. Keep the existing branch name for work already started.
- List linked branches first with `gh issue develop ISSUE --list --repo OWNER/REPO`. Reuse the branch for this work when it already exists. To create it, use `gh issue develop ISSUE --repo OWNER/REPO --branch-repo OWNER/REPO --base main --name BRANCH` or the equivalent linked-branch action in GitHub. Verify the link afterward. If the remote name exists without the intended link, inspect its issue and purpose before reusing it. If GitHub cannot link it, report the issue URL and the branch step still pending.
- Check out the branch when the request includes working on it locally. Preserve local changes and report separately whether the remote link and local checkout succeeded. Apply existing Project metadata only when the intended project and values are known.
