# Harness Engineering Demo — Spring Boot

A working Spring Boot project that demonstrates all **5 Pillars of Harness Engineering** from `Harness_Engineering.md`.

Every file exists for a reason tied to a specific pillar. The comments in each file explain _which_ pillar it implements and _why_ the design decision was made.

---

## What Is This?

This project answers the question: *"What does a Harness-Engineered Spring Boot project actually look like?"*

The application is an **Order Management API**. That is just the domain — the real content is the harness infrastructure surrounding it.

---

## The 5 Pillars — Where to Find Them

| Pillar | File(s) | What to Look For |
|---|---|---|
| **Context Engineering** (Phase 2 foundation) | [CLAUDE.md](CLAUDE.md) | Soft constraints loaded at session start — project conventions the agent sees automatically |
| **Pillar 1 — Tool Orchestration** | [.claude/claude.json](.claude/claude.json), [.claude/settings.json](.claude/settings.json) | Four MCP servers (GitHub, Jira, read-only Postgres, Slack) each annotated with tool category, SDLC stage, and security note; explicit tool allowlist |
| **Pillar 2 — Feedback Loops** | [.claude/hooks/post_tool_use_compile.sh](.claude/hooks/post_tool_use_compile.sh), [.github/workflows/ai-code-review.yml](.github/workflows/ai-code-review.yml) | PostToolUse hook runs `mvn compile` after every Java edit and filters output to `[ERROR]` lines only |
| **Pillar 3 — Sandboxing** | [.claudeignore](.claudeignore), [.claude/settings.json](.claude/settings.json) | Credential file exclusions, Bash command allowlist |
| **Pillar 4 — Guardrails** | [.claude/hooks/pre_tool_use_guardrail.sh](.claude/hooks/pre_tool_use_guardrail.sh), [.claude/hooks/post_tool_use_cost_guard.py](.claude/hooks/post_tool_use_cost_guard.py), [scripts/pre-commit](scripts/pre-commit), [.github/workflows/ai-code-review.yml](.github/workflows/ai-code-review.yml) | Blocked destructive commands, cost circuit breaker, pre-commit hard enforcement, AI policy review in CI |
| **Pillar 5 — Multi-Agent** | [scripts/multi_agent_orchestration.py](scripts/multi_agent_orchestration.py) | Orchestrator/Explorer/Doer/Reviewer pattern via Claude API |

---

## Project Structure

```
harness-engineering-demo/
│
├── CLAUDE.md                          ← Context Engineering: soft constraints
├── .claudeignore                      ← Pillar 3: credential isolation
│
├── .claude/
│   ├── claude.json                    ← Pillar 1: MCP servers (GitHub, Jira, Postgres-RO, Slack)
│   ├── settings.json                  ← Pillar 1+3: tool allowlist, hooks wiring
│   └── hooks/
│       ├── post_tool_use_compile.sh   ← Pillar 2: feedback loop (compile on edit)
│       ├── pre_tool_use_guardrail.sh  ← Pillar 3+4: block destructive commands
│       └── post_tool_use_cost_guard.py← Pillar 4: cost circuit breaker
│
├── scripts/
│   ├── pre-commit                     ← Pillar 4: hard enforcement (credentials, PII, coverage)
│   └── multi_agent_orchestration.py  ← Pillar 5: Planner/Explorer/Doer/Reviewer
│
├── .github/workflows/
│   └── ai-code-review.yml             ← Pillar 2+4: AI policy review on every PR
│
├── src/main/java/com/example/harness/
│   ├── controller/OrderController.java    ← @PreAuthorize on every endpoint
│   ├── service/OrderService.java          ← Constructor injection, orElseThrow
│   ├── repository/                        ← Named params only — no SQL concat
│   ├── domain/                            ← JPA entities
│   ├── dto/                               ← Java records (immutable)
│   └── exception/                         ← Domain exceptions + global handler
│
├── src/main/resources/db/migration/
│   ├── V1__create_orders_schema.sql       ← Flyway migration (tested in Testcontainers)
│   └── V2__seed_test_products.sql
│
└── src/test/java/com/example/harness/
    ├── AbstractIntegrationTest.java       ← Testcontainers PostgreSQL base
    ├── controller/OrderControllerIntegrationTest.java
    └── service/OrderServiceTest.java
```

---

## Quick Start

### 1. Local dev (H2 in-memory)

```bash
mvn spring-boot:run
```

API available at `http://localhost:8080`. Basic auth: `demo-user` / `demo-pass`.

### 2. Run tests (Testcontainers — requires Docker)

```bash
mvn clean test
```

The integration tests spin up a real PostgreSQL container. Flyway migrations run against it — exactly as in production.

### 3. Install the pre-commit hook

```bash
cp scripts/pre-commit .git/hooks/pre-commit
chmod +x .git/hooks/pre-commit
```

Now try staging a file with `@Autowired` on a field — the hook will block it.

### 4. Activate MCP servers (Pillar 1 — Tool Orchestration)

`.claude/claude.json` contains stubs for four MCP servers. To activate one, set its environment variables and Claude Code will connect automatically:

```bash
# GitHub — read PR diffs, post review comments, fetch issues
export GITHUB_TOKEN=ghp_...

# Jira — read epics, create user stories, update ticket status
export JIRA_BASE_URL=https://yourorg.atlassian.net
export JIRA_EMAIL=you@example.com
export JIRA_API_TOKEN=...

# Read-only Postgres replica — inspect schema, run SELECT queries
export POSTGRES_READONLY_CONNECTION_STRING=postgresql://readonly:pass@replica:5432/db

# Slack — post triage summaries to incident channels
export SLACK_BOT_TOKEN=xoxb-...
export SLACK_TEAM_ID=T...
```

Once set, Claude Code will expose these as additional tools in the agent loop. Activate one server at a time and verify the tool schema is deterministic before adding the next — ambiguous tool descriptions cause the agent to hallucinate invocation patterns (Harness_Engineering.md — Pillar 1, "The Engineering Challenge").

### 5. Run the multi-agent demo

```bash
# Dry run — shows the orchestration structure without API calls
python scripts/multi_agent_orchestration.py --dry-run

# Live run — requires ANTHROPIC_API_KEY
export ANTHROPIC_API_KEY=sk-ant-...
python scripts/multi_agent_orchestration.py
```

---

## The Three Phases, Side by Side

The same bug fix under each paradigm — see [OrderService.java](src/main/java/com/example/harness/service/OrderService.java):

### Phase 1 — Prompt Engineering
```
Human: "Fix the NullPointerException on line 42."
AI:    [suggests fix for that one line]
Human: [copies fix, recompiles manually, re-runs tests manually]
```

The human is the execution layer. The fix may miss three other callers with the same pattern.

### Phase 2 — Context Engineering
```
Human: "Here is OrderService, the repository interface, and our coding standards.
        Fix the NullPointerException."
AI:    [better fix, informed by full class and conventions doc]
Human: [still copies and compiles manually]
```

Better output, still human execution.

### Phase 3 — Harness Engineering
```
Human: "Fix the NullPointerException in the order flow."
```
Agent:
1. **Reads** `OrderService.java` — locates the NPE
2. **Greps** for all `orderRepository.findById()` call sites
3. **Reads** `CLAUDE.md` — confirms `orElseThrow(ResourceNotFoundException::new)` standard
4. **Edits** all affected files
5. **Hook fires** — `mvn compile` runs, errors fed back (filtered to 3 lines, not 15,000 tokens)
6. **Runs** `mvn clean test` — tests pass
7. **Pre-commit guardrail** scans staged changes — no credential, no PII, no `@Autowired`
8. **Commits** with semantic message

Human role: review the PR.

---

## Key Design Decisions

### Why Testcontainers instead of H2?

H2 passes migration tests that fail on real PostgreSQL syntax (`gen_random_uuid()`, array types, `ON CONFLICT`). The harness enforces real-database testing because the alternative produces false confidence. See [AbstractIntegrationTest.java](src/test/java/com/example/harness/AbstractIntegrationTest.java).

### Why filter Maven output in the hook?

A mid-size Spring Boot project produces 3,000–15,000 tokens of Maven output. The `post_tool_use_compile.sh` hook filters to `[ERROR]` lines only — 50–300 tokens. The agent reasons better from a clean signal. See the "Noisy Feedback Loop" anti-pattern in `Harness_Engineering.md`.

### Why are guardrails in a shell script AND in `CLAUDE.md`?

`CLAUDE.md` is a soft constraint — the model reads it but may forget it under long context or time pressure. The pre-commit hook is a hard constraint — it runs programmatically regardless of what the model remembers. Both layers exist because one relies on model compliance and the other does not. See the "Soft Guardrail" anti-pattern.

### Why does the multi-agent script use different models per agent?

Cost reality: Explorer scans files mechanically — Haiku costs ~1/25th of Opus for the same token count. Reviewer needs deep security reasoning — that is where Opus earns its cost. Model routing is not about capability alone; it is about matching model cost to task complexity. See the model routing table in `Harness_Engineering.md` Pillar 5.

---

## API Reference

All endpoints require Basic Auth (`demo-user` / `demo-pass`).

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/v1/orders` | Create an order |
| `GET` | `/api/v1/orders/{orderId}` | Get order by ID |
| `GET` | `/api/v1/orders/user/{userId}` | Get all orders for a user |
| `DELETE` | `/api/v1/orders/{orderId}` | Cancel an order |
| `GET` | `/actuator/health` | Health check (unauthenticated) |

### Create order example

```bash
curl -u demo-user:demo-pass \
  -X POST http://localhost:8080/api/v1/orders \
  -H "Content-Type: application/json" \
  -d '{
    "userId": "<user-uuid>",
    "items": [
      {"productId": "a1b2c3d4-0000-0000-0000-000000000001", "quantity": 2}
    ]
  }'
```

---

## Harness Maturity — This Project Is Level 2→3

Using the maturity model from `Harness_Engineering.md`:

| Level | Status |
|---|---|
| Level 0 — Ad Hoc | ✅ Beyond |
| Level 1 — Prompt Standards | ✅ CLAUDE.md present |
| Level 2 — Configured Harness | ✅ settings.json, .claudeignore, basic hooks |
| Level 3 — Governed Harness | ✅ All 5 pillars present, pre-commit guardrails, cost circuit breaker |
| Level 4 — Platform Harness | ❌ Requires: central policy engine, cost attribution per team, red-team testing |

This project reaches Level 3. Level 4 requires an engineering platform team operating the harness as an internal product.
