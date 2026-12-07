# Runs the ship-next skill in a fresh Claude Code session per roadmap item.
# Usage: .\scripts\autopilot.ps1 [-MaxItems 1]
param([int]$MaxItems = 1)

$log = "autopilot.log"

if (git status --porcelain) {
    Write-Error "Working tree is not clean. Commit or stash first."
    exit 1
}

for ($i = 1; $i -le $MaxItems; $i++) {
    $stamp = Get-Date -Format "yyyy-MM-dd HH:mm:ss"
    "=== Run $i of $MaxItems ($stamp) ===" | Tee-Object -FilePath $log -Append
    $out = claude -p "/ship-next" --permission-mode acceptEdits --max-turns 150 2>&1 | Out-String
    $out | Add-Content -Path $log
    $result = ($out -split "`r?`n" | Where-Object { $_ -match '^RESULT: ' } | Select-Object -Last 1)
    if ($result) { Write-Output $result } else { Write-Output "No RESULT line found, see $log" }

    if ($result -like "RESULT: DONE*") { continue }
    elseif ($result -like "RESULT: COMPLETE*") { Write-Output "Roadmap complete."; exit 0 }
    elseif ($result -like "RESULT: BLOCKED*") { Write-Output "Blocked. See docs/BLOCKED.md and the open PR."; exit 2 }
    else { Write-Error "Unexpected result. Stopping."; exit 3 }
}
