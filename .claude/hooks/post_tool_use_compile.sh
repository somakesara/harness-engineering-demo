#!/bin/bash
# ─────────────────────────────────────────────────────────────────────────────
# PILLAR 2: Automated Feedback Loop — PostToolUse hook
#
# Triggered by: every Edit or Write tool call that touches a .java file.
# Purpose:      Run `mvn compile` immediately after the agent writes Java code.
#               Filter the output down to actionable ERROR lines only.
#               Feed clean, structured errors back into the agent context.
#
# Why this matters (from Harness_Engineering.md):
#   "The feedback loop runs *during* the agentic loop, not after. The agent
#    receives compilation errors before it attempts the next step — it corrects
#    in context rather than building on broken foundations."
#
# Anti-pattern this prevents:
#   "The Noisy Feedback Loop" — piping full Maven output (3,000–15,000 tokens)
#   back to the agent. This hook strips everything except [ERROR] lines.
# ─────────────────────────────────────────────────────────────────────────────

set -euo pipefail

HOOK_INPUT=$(cat)
TOOL_NAME=$(echo "$HOOK_INPUT" | python3 -c "import sys,json; d=json.load(sys.stdin); print(d.get('tool_name',''))" 2>/dev/null || echo "")
FILE_PATH=$(echo "$HOOK_INPUT" | python3 -c "import sys,json; d=json.load(sys.stdin); p=d.get('tool_input',{}); print(p.get('file_path',''))" 2>/dev/null || echo "")

# Only run for Java file edits
if [[ "$FILE_PATH" != *.java ]]; then
  exit 0
fi

echo "[HARNESS/Pillar2] Java file edited — running incremental compile..."

# Run Maven compile, capture all output
COMPILE_OUTPUT=$(mvn compile -q 2>&1) || COMPILE_FAILED=true

if [[ "${COMPILE_FAILED:-false}" == "true" ]]; then
  echo ""
  echo "╔══════════════════════════════════════════════════════════════╗"
  echo "║  COMPILATION FAILED — Harness Feedback (filtered signal)    ║"
  echo "╚══════════════════════════════════════════════════════════════╝"
  echo ""

  # ── Filter: only emit [ERROR] lines — strips Maven noise ─────────────────
  # Full output can be 3,000–15,000 tokens. This produces 50–300 tokens.
  ERROR_LINES=$(echo "$COMPILE_OUTPUT" | grep -E "^\[ERROR\]" | head -30)

  if [[ -z "$ERROR_LINES" ]]; then
    # Fallback: if grep finds nothing, emit last 20 lines
    echo "$COMPILE_OUTPUT" | tail -20
  else
    echo "$ERROR_LINES"
  fi

  echo ""
  echo "[HARNESS/Pillar2] Fix the errors above before proceeding."
  exit 1
fi

echo "[HARNESS/Pillar2] Compilation SUCCESS — proceeding."
exit 0
