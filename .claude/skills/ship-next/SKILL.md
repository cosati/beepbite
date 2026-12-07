---
name: ship-next
description: Implement the next unchecked item in the Active section of docs/ROADMAP.md, open a PR, review it, resolve comments, wait for CI, merge, and report the result.
---

Ship exactly one roadmap item, from branch to merge. Read `CLAUDE.md` and `docs/WORKFLOW.md` first if you have not in this session.

## Steps

1. **Pick the item.** Run `git checkout main && git pull`. The working tree must be clean, otherwise stop with `RESULT: BLOCKED`. Take the first unchecked item in the **Active** section of `docs/ROADMAP.md`. Before creating anything, check for existing work on that item: `gh pr list --state open`, `git branch -a`, and the code itself. If an open PR or a `feat/` branch for this item exists, check it out and continue from the first step that is not done yet (read `docs/BLOCKED.md` if it exists, and the PR comments). Implement only what is missing. Do not open a second PR for the same item. If there is none, print `RESULT: COMPLETE` and stop.  
2. **Branch and build.** Create `feat/<short-name>`. Implement the item in small commits, with tests and the doc updates that `CLAUDE.md` requires. Run the full tests locally (`cd backend && ./mvnw test`, `cd frontend && npm test`, as far as those exist yet) until they pass.
3. **Open the PR.** Push the branch and open a pull request with the GitHub tools (or `gh pr create`). The body states the roadmap item, what changed, and how it was tested.
4. **Review.** Run the project's `/code-review` skill on the PR. Fix every blocker and major finding, push, and review again. Do at most two review rounds. Mention remaining minor findings in a PR comment.
5. **Resolve comments.** If the PR has review comments (from the review or from the maintainer), address each one with a commit, reply on the thread with what changed, and resolve it when the GitHub tools allow it. If a comment is ambiguous or asks for something outside the roadmap item, do not guess: go to step 7.
6. **CI and merge.** Tick the item in `docs/ROADMAP.md` as the last commit on the feature branch and push it. Run `gh pr checks --watch`. If CI fails, fix and push, at most twice. When CI is green and no blocker or major finding is open, squash-merge with `gh pr merge --squash --delete-branch`, then run `git checkout main && git pull`.
7. **If you cannot finish.** Leave the PR open, write what went wrong and what you tried to `docs/BLOCKED.md` on the feature branch (commit it), and stop. When a blocked item is resumed and finishes, delete docs/BLOCKED.md in the same PR.

## Rules

- Never merge with a failing check, an open blocker or major finding, or an unresolved ambiguous comment.
- Never edit `.github/workflows/` or `deploy/` unless the roadmap item names them. If a change there seems needed, go to step 7.
- Never force-push, never rewrite history on `main`, never skip hooks.
- Do not start the next item. One item per run.
- Follow the style rules in `CLAUDE.md`, including no em dashes in docs, comments and commit messages.
- End commit messages with the attribution lines that the session instructions give, if any.

## Final line

The last line of your output must be exactly one of these, so that scripts can read it:

- `RESULT: DONE <item number>`
- `RESULT: BLOCKED <item number>`
- `RESULT: COMPLETE`
