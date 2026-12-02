---
name: betsphere-pr
description: Prepare or publish a BetSphere GitHub pull request from its issue, committed diff and verified test evidence.
---

# BetSphere pull requests

Read the [PR template](../../../.github/pull_request_template.md), the related issue and the committed diff from the intended base to the head branch. Use `main` as the base unless the task specifies another branch. Check the working tree for uncommitted changes that are outside the PR. Write the title and body in English. Describe actual behavior, add screenshots for visual changes when available, and explain migration or deployment effects when applicable.

- Compare the diff with the issue's acceptance criteria. Use `Closes #NUMBER` only if the PR completes the issue and targets the default branch. For partial work, use `Refs #NUMBER` and ensure GitHub will leave the issue open. GitHub may link a PR automatically when its head branch was linked to the issue. For partial work use an unlinked head branch or verify that the closing association has been removed.
- List the verification actually run with its result. Record pending or blocked verification with the reason. Report a Full CI result only when verified for the published head commit.
- Return the title and body for drafting requests. When asked to publish, verify the repository, base, remote head and intended commit before pushing or creating the PR. Check whether there is already an open PR for this head and base. Reuse an existing PR and update it only when requested. Create through the GitHub connector, GitHub web UI or `gh pr create --repo OWNER/REPO --base BASE --head HEAD --title TITLE --body-file BODY_FILE` after pushing the intended head. Add `--draft` when requested or when publishing explicitly incomplete work for early review. If creation returns an uncertain result, look up the PR before retrying.
- After publication, verify the PR URL, base, head, issue relationship and checks. Report queued checks as pending. If asked to monitor CI, check again until it finishes and report the observed result.
