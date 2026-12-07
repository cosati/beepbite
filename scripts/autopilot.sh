#!/usr/bin/env bash
# Runs the ship-next skill in a fresh Claude Code session per roadmap item.
# Usage: ./scripts/autopilot.sh [max_items]   (default 1)
# On Windows, run it in Git Bash or WSL, or use scripts/autopilot.ps1.
set -u

MAX_ITEMS="${1:-1}"
LOG="autopilot.log"

if [ -n "$(git status --porcelain)" ]; then
  echo "Working tree is not clean. Commit or stash first." >&2
  exit 1
fi

for i in $(seq 1 "$MAX_ITEMS"); do
  echo "=== Run $i of $MAX_ITEMS ($(date '+%F %T')) ===" | tee -a "$LOG"
  out=$(claude -p "/ship-next" --permission-mode acceptEdits --max-turns 150 2>&1)
  echo "$out" >> "$LOG"
  result=$(echo "$out" | grep -E '^RESULT: ' | tail -n 1)
  echo "${result:-No RESULT line found, see $LOG}"

  case "$result" in
    "RESULT: DONE"*) ;;                                  # continue with the next item
    "RESULT: COMPLETE"*) echo "Roadmap complete."; exit 0 ;;
    "RESULT: BLOCKED"*) echo "Blocked. See docs/BLOCKED.md and the open PR."; exit 2 ;;
    *) echo "Unexpected result. Stopping." >&2; exit 3 ;;
  esac
done
