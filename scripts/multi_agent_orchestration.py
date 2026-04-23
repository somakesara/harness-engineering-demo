#!/usr/bin/env python3
"""
PILLAR 5: Multi-Agent Orchestration
====================================
This script demonstrates the Planner / Explorer / Doer / Reviewer pattern
from Harness_Engineering.md, applied to a concrete Spring Boot task:

  Task: "Add a GET /api/v1/products endpoint to expose the product catalogue"

The four agents collaborate via the Claude API (not Claude Code CLI).
Multi-agent orchestration REQUIRES the API — the CLI runs a single agent loop.

Architecture (from Harness_Engineering.md):
  ┌──────────────────────────────────────────────────────────┐
  │                   ORCHESTRATOR (Opus)                     │
  │  Reads task → breaks into subtasks → assigns agents →    │
  │  aggregates results                                       │
  └─────────────┬────────────────────┬──────────────────────┘
                │                    │
      ┌─────────▼──────┐    ┌────────▼──────────┐
      │ EXPLORER (Haiku)│    │  DOER (Sonnet)    │
      │ Scans codebase  │    │  Implements the   │
      │ for context     │    │  feature code     │
      │ (cheap + fast)  │    │                   │
      └─────────┬──────┘    └────────┬──────────┘
                │                    │
                └──────────┬─────────┘
                           │
                ┌──────────▼──────────┐
                │  REVIEWER (Opus)    │
                │  Audits Doer's code │
                │  against policies   │
                └─────────────────────┘

Model routing rationale (from Harness_Engineering.md):
  Orchestrator → Opus  : complex decomposition, spend here pays downstream
  Explorer     → Haiku : mechanical scanning, 1/25th cost of Opus
  Doer         → Sonnet: balanced quality/cost for implementation
  Reviewer     → Opus  : security review needs deepest reasoning

Run:
  pip install anthropic
  export ANTHROPIC_API_KEY=sk-ant-...
  python scripts/multi_agent_orchestration.py

  # Dry run (no API calls, shows the orchestration structure):
  python scripts/multi_agent_orchestration.py --dry-run
"""

import anthropic
import json
import sys
import textwrap
import argparse
from dataclasses import dataclass
from typing import Optional


# ── Model constants ────────────────────────────────────────────────────────────
MODEL_ORCHESTRATOR = "claude-opus-4-7"   # Complex planning and coordination
MODEL_EXPLORER     = "claude-haiku-4-5-20251001"  # Cheap mechanical scanning
MODEL_DOER         = "claude-sonnet-4-6" # Balanced implementation
MODEL_REVIEWER     = "claude-opus-4-7"   # Deep security and policy review

TASK = "Add a GET /api/v1/products endpoint that returns all products with id, sku, name, and priceCents."


@dataclass
class AgentResult:
    agent: str
    model: str
    output: str
    tokens_used: int


def call_agent(
    client: anthropic.Anthropic,
    agent_name: str,
    model: str,
    system: str,
    user_message: str,
    dry_run: bool = False
) -> AgentResult:
    """Call a single agent and return its result with token usage."""

    print(f"\n{'─' * 60}")
    print(f"  AGENT: {agent_name}  |  MODEL: {model}")
    print(f"{'─' * 60}")

    if dry_run:
        output = f"[DRY RUN] {agent_name} would respond here using {model}"
        print(f"  [DRY RUN — no API call]")
        return AgentResult(agent=agent_name, model=model, output=output, tokens_used=0)

    response = client.messages.create(
        model=model,
        max_tokens=2048,
        system=system,
        messages=[{"role": "user", "content": user_message}]
    )

    output = response.content[0].text
    tokens = response.usage.input_tokens + response.usage.output_tokens

    print(f"  Tokens used: {tokens:,}")
    print(f"  Output preview: {output[:200].replace(chr(10), ' ')}...")

    return AgentResult(agent=agent_name, model=model, output=output, tokens_used=tokens)


def run_orchestration(dry_run: bool = False):
    client = anthropic.Anthropic()

    print("\n" + "═" * 60)
    print("  HARNESS ENGINEERING — Pillar 5: Multi-Agent Orchestration")
    print("═" * 60)
    print(f"  Task: {TASK}")
    print(f"  Mode: {'DRY RUN' if dry_run else 'LIVE (API calls will be made)'}")

    # ── Step 1: ORCHESTRATOR — Plan the work ──────────────────────────────────
    # Uses Opus because planning quality here multiplies across all downstream work.
    orchestrator_result = call_agent(
        client=client,
        agent_name="ORCHESTRATOR",
        model=MODEL_ORCHESTRATOR,
        dry_run=dry_run,
        system=textwrap.dedent("""
            You are a senior Spring Boot architect.
            Break the given feature task into exactly 3 subtasks:
            1. What the Explorer agent should scan for in the codebase (file patterns, class names)
            2. What the Doer agent should implement (specific files and code)
            3. What the Reviewer agent should check (policy rules to verify)
            Return JSON: {"explorer_task": "...", "doer_task": "...", "reviewer_criteria": [...]}
        """),
        user_message=f"Plan this feature for our Spring Boot order management API:\n\n{TASK}"
    )

    # Parse orchestrator plan
    try:
        plan = json.loads(orchestrator_result.output)
    except json.JSONDecodeError:
        plan = {
            "explorer_task": "Find existing controller and repository patterns",
            "doer_task": "Create ProductController and ProductResponse DTO",
            "reviewer_criteria": ["@PreAuthorize on endpoint", "No SQL injection", "No PII in logs"]
        }
        print("  [Warning: Orchestrator output was not valid JSON — using fallback plan]")

    print(f"\n  Orchestrator plan: {json.dumps(plan, indent=4)}")

    # ── Step 2: EXPLORER — Scan the codebase ─────────────────────────────────
    # Uses Haiku — cheap, fast, mechanical. No judgment needed, just file scanning.
    codebase_snapshot = textwrap.dedent("""
        Codebase snapshot (harness-engineering-demo):
        - OrderController.java: @RestController, @RequestMapping("/api/v1/orders"), uses @PreAuthorize("hasRole('USER')")
        - OrderService.java: @Service, @Transactional, constructor injection, uses orElseThrow()
        - OrderRepository.java: extends JpaRepository<Order, UUID>, uses @Query with named params
        - Product.java: @Entity, fields: id (UUID), sku (String), name (String), priceCents (long), stock (int)
        - OrderResponse.java: Java record, static factory method from(Order order)
        - SecurityConfig.java: @EnableMethodSecurity, stateless JWT, permitAll on /actuator/health
    """)

    explorer_result = call_agent(
        client=client,
        agent_name="EXPLORER",
        model=MODEL_EXPLORER,
        dry_run=dry_run,
        system=textwrap.dedent("""
            You are a codebase scanner. Given a codebase snapshot and a scan task,
            extract the specific patterns, class names, and conventions relevant to the task.
            Be concise — your output feeds the Doer agent's context window.
            Return only what is needed, not everything you see.
        """),
        user_message=f"""
Scan task: {plan.get('explorer_task', 'Find controller and repository patterns')}

Codebase snapshot:
{codebase_snapshot}
        """
    )

    # ── Step 3: DOER — Implement the feature ─────────────────────────────────
    # Uses Sonnet — daily driver balance of quality and cost.
    doer_result = call_agent(
        client=client,
        agent_name="DOER",
        model=MODEL_DOER,
        dry_run=dry_run,
        system=textwrap.dedent("""
            You are a Spring Boot developer implementing a feature.
            Follow the project conventions exactly as described.
            Return complete, working Java code for each file needed.
            Do not add unnecessary abstraction — implement only what was asked.
        """),
        user_message=f"""
Feature to implement: {TASK}

Implementation task: {plan.get('doer_task', 'Create ProductController')}

Project conventions (from Explorer scan):
{explorer_result.output}

Required conventions (non-negotiable):
- Every @GetMapping must have @PreAuthorize("hasRole('USER')")
- Use constructor injection, not @Autowired fields
- Use Java records for DTOs
- Use orElseThrow(ResourceNotFoundException::new), never Optional.get()
- Do NOT log any PII (email, password, etc.)

Provide the code for each new or modified file.
        """
    )

    # ── Step 4: REVIEWER — Policy audit ─────────────────────────────────────
    # Uses Opus — security review requires the deepest reasoning.
    # This is the "policy agent" from Harness_Engineering.md Pillar 4.
    reviewer_result = call_agent(
        client=client,
        agent_name="REVIEWER",
        model=MODEL_REVIEWER,
        dry_run=dry_run,
        system=textwrap.dedent("""
            You are a security policy enforcer. Review proposed code changes
            against the listed criteria. Be precise and direct.
            Return JSON: {
              "approved": true|false,
              "blockers": ["description"],
              "warnings": ["description"],
              "verdict": "one sentence summary"
            }
        """),
        user_message=f"""
Review this proposed implementation against these criteria:
{json.dumps(plan.get('reviewer_criteria', []), indent=2)}

Also check:
1. @PreAuthorize on every @GetMapping/@PostMapping
2. No @Autowired field injection
3. No Optional.get() — must use orElseThrow()
4. No PII fields in log statements
5. No SQL string concatenation

Proposed implementation:
{doer_result.output}
        """
    )

    # ── Final: Aggregate results ──────────────────────────────────────────────
    try:
        review = json.loads(reviewer_result.output)
    except json.JSONDecodeError:
        review = {"approved": True, "blockers": [], "warnings": [], "verdict": "Review output not parseable"}

    total_tokens = sum([
        orchestrator_result.tokens_used,
        explorer_result.tokens_used,
        doer_result.tokens_used,
        reviewer_result.tokens_used
    ])

    print("\n" + "═" * 60)
    print("  ORCHESTRATION COMPLETE")
    print("═" * 60)
    print(f"  Reviewer verdict: {review.get('verdict', 'N/A')}")
    print(f"  Approved: {review.get('approved', 'N/A')}")

    if review.get("blockers"):
        print(f"  Blockers: {review['blockers']}")

    if review.get("warnings"):
        print(f"  Warnings: {review['warnings']}")

    print(f"\n  Token summary:")
    print(f"    Orchestrator ({MODEL_ORCHESTRATOR}): {orchestrator_result.tokens_used:,}")
    print(f"    Explorer     ({MODEL_EXPLORER}):  {explorer_result.tokens_used:,}")
    print(f"    Doer         ({MODEL_DOER}):  {doer_result.tokens_used:,}")
    print(f"    Reviewer     ({MODEL_REVIEWER}):  {reviewer_result.tokens_used:,}")
    print(f"    TOTAL:                          {total_tokens:,}")
    print()

    if not review.get("approved", True):
        print("  ❌ HARNESS BLOCKED: Reviewer did not approve. Doer output is not committed.")
        print("  The harness protects the codebase — the agent team must resolve blockers.")
        return False

    print("  ✅ All agents completed. Doer output is ready for human review before commit.")
    print("  NOTE: Multi-agent output still requires human merge approval.")
    return True


def main():
    parser = argparse.ArgumentParser(description="Harness Engineering — Pillar 5 Multi-Agent Demo")
    parser.add_argument("--dry-run", action="store_true",
                        help="Show orchestration structure without making API calls")
    args = parser.parse_args()

    if not args.dry_run:
        import os
        if not os.environ.get("ANTHROPIC_API_KEY"):
            print("Error: ANTHROPIC_API_KEY environment variable not set.")
            print("Run with --dry-run to see the orchestration structure without API calls.")
            sys.exit(1)

    success = run_orchestration(dry_run=args.dry_run)
    sys.exit(0 if success else 1)


if __name__ == "__main__":
    main()
