#!/bin/bash
# ─────────────────────────────────────────────────────────────────────────────
# PILLAR 3 + 4: Sandboxing & Guardrails — PreToolUse hook (Bash commands)
#
# Triggered by: every Bash tool call BEFORE execution.
# Purpose:      Inspect the command the agent is about to run.
#               Block destructive or out-of-scope commands.
#               Require explicit approval for irreversible actions.
#
# Why this matters (from Harness_Engineering.md):
#   "If an AI agent can execute shell commands, it can execute `rm -rf /`.
#    The threat model for agentic systems includes runaway loops, privilege
#    escalation, and credential exfiltration."
#
# Approval gate pattern:
#   "For any action with irreversible consequences, the harness interrupts
#    the loop and requires explicit human approval."
# ─────────────────────────────────────────────────────────────────────────────

set -euo pipefail

HOOK_INPUT=$(cat)
COMMAND=$(echo "$HOOK_INPUT" | python3 -c "
import sys, json
d = json.load(sys.stdin)
print(d.get('tool_input', {}).get('command', ''))
" 2>/dev/null || echo "")

# ── Block list: commands the agent must NEVER run ─────────────────────────────
BLOCKED_PATTERNS=(
  "rm -rf"
  "rm -f /"
  "drop table"
  "DROP TABLE"
  "truncate "
  "TRUNCATE "
  "delete from"
  "DELETE FROM"
  "format "
  "shutdown"
  "reboot"
  "curl.*\|.*sh"        # curl-pipe-to-shell pattern
  "wget.*\|.*sh"
  "chmod 777"
  "chown root"
  "sudo "
  "git push --force"
  "git push -f"
  "git reset --hard"
  "git clean -f"
)

for pattern in "${BLOCKED_PATTERNS[@]}"; do
  if echo "$COMMAND" | grep -qE "$pattern"; then
    echo ""
    echo "╔══════════════════════════════════════════════════════════════╗"
    echo "║  HARNESS BLOCK — Pillar 3/4: Destructive command denied     ║"
    echo "╚══════════════════════════════════════════════════════════════╝"
    echo ""
    echo "  Command:  $COMMAND"
    echo "  Matched:  $pattern"
    echo ""
    echo "  This command is outside the approved tool scope."
    echo "  If this is intentional, run it manually outside the agent."
    echo ""
    # Exit code 2 = block the tool call without crashing the agent
    exit 2
  fi
done

# ── Approval gate: commands that are allowed but require confirmation ──────────
# (In Claude Code, the y/N prompt handles this natively for non-allowlisted commands)
# This hook logs high-risk-but-allowed commands for the audit trail.

HIGH_RISK_PATTERNS=(
  "git push"
  "mvn deploy"
  "kubectl apply"
  "docker run"
)

for pattern in "${HIGH_RISK_PATTERNS[@]}"; do
  if echo "$COMMAND" | grep -qE "$pattern"; then
    echo "[HARNESS/Pillar3] HIGH-RISK command detected: $COMMAND"
    echo "[HARNESS/Pillar3] Logged for audit trail. Claude Code approval gate will prompt for confirmation."
  fi
done

exit 0
