# Development workflow with Claude Code

This project can be built feature by feature with little supervision. Claude Code takes the next item from `docs/ROADMAP.md`, builds it on a branch, opens a pull request, reviews it, resolves comments, waits for CI, merges, and stops. A small script repeats that for a chosen number of items, using a fresh session each time so the context stays small.

You can still work by hand at any point. The roadmap and the pull requests are the shared state.

## The pieces

| File | Purpose |
|---|---|
| `docs/ROADMAP.md` | Ordered work items. Only the **Active** section is picked up automatically |
| `.claude/skills/ship-next/SKILL.md` | The skill `/ship-next`: ships one roadmap item from branch to merge |
| `.claude/settings.json` | Permissions for the project: allowed git, `gh`, Maven, npm and Docker commands, the GitHub MCP server, and denied dangerous commands |
| `scripts/autopilot.sh`, `scripts/autopilot.ps1` | Run `/ship-next` for up to N items, one fresh session each |
| `/code-review` skill (project skill) | The review step. It must report findings with a severity (blocker, major, minor) |
| `CLAUDE.md` | Project rules every session reads, including the rules below |

## One-time setup

1. **GitHub CLI:** install `gh` and run `gh auth login`. The skill uses `gh` to wait for CI and to merge.
2. **GitHub MCP server:** connect it in Claude Code and check the name with `/mcp`. `.claude/settings.json` allows a server named `github` (`mcp__github`). If yours has another name, edit that line. Its token needs permission to read and write pull requests and contents on this repository.
3. **Branch protection on `main`** (GitHub: Settings, Branches, add rule):
   - Require status checks to pass before merging, and select the CI job from `.github/workflows` once it exists (item 1 of the roadmap creates it).
   - Block force pushes and deletion of `main`.
   - Do not require approvals. You cannot approve a pull request you opened yourself, and the agent should not approve its own work. The required CI check is the gate.
4. **Allow squash merges** in the repository settings, and enable "Automatically delete head branches".
5. **Review skill:** make sure `/code-review` runs the project skill and not a built-in command with the same name. If it does not, rename the project skill (for example `/review-slice`) and use that name in step 4 of `.claude/skills/ship-next/SKILL.md`. For an independent review, have the skill hand the diff to a separate subagent, so the author does not grade its own work.
6. Make the shell script executable once: `git update-index --chmod=+x scripts/autopilot.sh`.

## Running it

Start small. Do one item first and read the pull request and the review before running more.

```bash
./scripts/autopilot.sh        # one roadmap item
./scripts/autopilot.sh 3      # up to three items, stops early on any problem
```
On Windows PowerShell: `.\scripts\autopilot.ps1 -MaxItems 3`.

To ship one item interactively instead, start `claude` in the repo and run `/ship-next`.

Each run appends to `autopilot.log` (add it to `.gitignore`). The last line of every run is one of:
- `RESULT: DONE <n>`: the pull request is merged and the item is ticked.
- `RESULT: BLOCKED <n>`: the pull request stays open and `docs/BLOCKED.md` on that branch says what went wrong.
- `RESULT: COMPLETE`: no active items are left.

## Stop conditions

The skill stops, leaves the pull request open and writes `docs/BLOCKED.md` when:
- CI is still failing after two fix attempts.
- A blocker or major review finding is still open after two review rounds.
- A comment is ambiguous or asks for work outside the roadmap item.
- The change would need edits to `.github/workflows/` or `deploy/` that the item does not name.
- The working tree is not clean at the start.

The script also stops on any unexpected output. Nothing is merged in these cases.

## Reviewing between runs

You can leave comments on an open pull request at any time. The next run of `/ship-next` for that branch is not automatic, so after commenting, start `claude` on the branch and say "address the comments on this PR, then continue with the merge steps of ship-next". Comments left on a pull request that is already merged are not picked up. Put them into the roadmap as a new item instead.

## Guardrails

- Keep the first runs at one item. Read the diff, the review and the tests.
- Keep a human gate for deployment, workflows, and any change to the database schema once real data exists.
- Do not use `--dangerously-skip-permissions` on your own machine. The permission list in `.claude/settings.json` covers this loop.
- The agent never force-pushes and never works on `main` except to tick the roadmap item after a merge.
- Cost: each run is a full Claude Code session with tests and a review. Check your usage after the first few items.

## Troubleshooting

| Problem | Likely cause and fix |
|---|---|
| Run stops asking for permission | A tool is missing in `.claude/settings.json`. Add it, or run `/permissions` to see what was denied |
| GitHub tools not available in `claude -p` | The MCP server is not connected in this project, or its name differs from `github` in the settings |
| Pull request opens but cannot be merged | Branch protection requires a check that does not exist, or approvals are required. Fix the rule |
| `/code-review` runs the wrong thing | Name clash with a built-in command. Rename the project skill |
| "Working tree is not clean" | Commit or stash your changes before running the script |
| Review comments are not posted | The token lacks write access to pull requests |
