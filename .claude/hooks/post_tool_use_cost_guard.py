#!/usr/bin/env python3
"""
PILLAR 4: Guardrails — Cost Circuit Breaker (PostToolUse hook)

Triggered by: every tool call.
Purpose:      Read session cost from hook input. Block the agent loop if
              cumulative cost exceeds the configured threshold.

Why this matters (from Harness_Engineering.md):
  "Anti-Pattern 4: The Runaway Loop Budget — the agent spent $80 on a task
   that should have cost $2. A common failure mode: agent cannot fix a test
   because there is a genuine ambiguity in requirements. Rather than stopping,
   it retries with variations, consuming tokens on each iteration."

Circuit breaker pattern:
  Hard limits — maximum tokens per session, maximum retries per subtask,
  cost alert threshold with automatic pause. These are not optional features.
  They are safety rails.
"""

import json
import sys
import os

# ── Configuration — adjust per team budget ───────────────────────────────────
COST_LIMIT_USD = float(os.environ.get("HARNESS_COST_LIMIT_USD", "5.00"))
TOKEN_LIMIT = int(os.environ.get("HARNESS_TOKEN_LIMIT", "500000"))

def main():
    try:
        hook_input = json.load(sys.stdin)
    except (json.JSONDecodeError, EOFError):
        # Hook input unavailable — allow execution to continue
        sys.exit(0)

    session_stats = hook_input.get("session_stats", {})
    session_cost = session_stats.get("total_cost_usd", 0.0)
    input_tokens = session_stats.get("total_input_tokens", 0)
    output_tokens = session_stats.get("total_output_tokens", 0)
    total_tokens = input_tokens + output_tokens

    # ── Cost circuit breaker ──────────────────────────────────────────────────
    if session_cost > COST_LIMIT_USD:
        decision = {
            "decision": "block",
            "reason": (
                f"[HARNESS/Pillar4] CIRCUIT BREAKER TRIGGERED\n"
                f"  Session cost: ${session_cost:.4f} exceeds limit of ${COST_LIMIT_USD:.2f}\n"
                f"  Total tokens: {total_tokens:,}\n"
                f"\n"
                f"  The agent has consumed more than the allowed budget for this session.\n"
                f"  This is a safety rail — not a bug.\n"
                f"\n"
                f"  Actions:\n"
                f"  1. Review what the agent has done so far (git diff, git log)\n"
                f"  2. If the work is correct, commit and continue in a new session\n"
                f"  3. If the agent is looping, investigate the root cause before restarting\n"
                f"  4. To raise the limit: set HARNESS_COST_LIMIT_USD env var"
            )
        }
        print(json.dumps(decision))
        sys.exit(0)

    # ── Token circuit breaker ─────────────────────────────────────────────────
    if total_tokens > TOKEN_LIMIT:
        decision = {
            "decision": "block",
            "reason": (
                f"[HARNESS/Pillar4] TOKEN CIRCUIT BREAKER TRIGGERED\n"
                f"  Total tokens: {total_tokens:,} exceeds limit of {TOKEN_LIMIT:,}\n"
                f"  Session cost: ${session_cost:.4f}\n"
                f"\n"
                f"  Consider running /compact to summarise the context,\n"
                f"  or break this task into smaller sessions."
            )
        }
        print(json.dumps(decision))
        sys.exit(0)

    # ── Budget warning (no block — informational) ─────────────────────────────
    cost_pct = (session_cost / COST_LIMIT_USD) * 100
    if cost_pct > 70:
        print(
            f"[HARNESS/Pillar4] Cost warning: ${session_cost:.4f} "
            f"({cost_pct:.0f}% of ${COST_LIMIT_USD:.2f} limit)",
            file=sys.stderr
        )

    sys.exit(0)


if __name__ == "__main__":
    main()
