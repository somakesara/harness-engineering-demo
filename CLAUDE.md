# CLAUDE.md — Harness Engineering Demo Project

> This file is automatically loaded by Claude Code at session start.
> It is the **Context Engineering layer** (Phase 2) that sits beneath the Harness Engineering layer (Phase 3).
> Rules here are soft constraints — they guide the model. The hooks in `.claude/hooks/` are hard constraints — they enforce.

## Project Summary

A Spring Boot 3.3 / Java 21 REST API demonstrating all 5 pillars of Harness Engineering.
Domain: **Order Management** — users place orders, orders contain line items, items reference a product catalogue.

## Architecture

```
controller/       HTTP layer — @RestController, @PreAuthorize on every endpoint
service/          Business logic — @Service, @Transactional
repository/       Data access — Spring Data JPA interfaces only, never @Query with string concat
domain/           JPA @Entity classes
dto/              Request/Response records — immutable, validated with @Valid
config/           SecurityConfig, JacksonConfig
exception/        @ControllerAdvice global handler, custom exceptions
resources/
  db/migration/   Flyway SQL scripts — versioned V{n}__{description}.sql
```

## Non-Negotiable Rules (enforced by hooks — violations block commits)

### Security
- Every `@GetMapping`, `@PostMapping`, `@PutMapping`, `@DeleteMapping` on a controller **must** have `@PreAuthorize`
- Never use `@Autowired` on fields — use constructor injection only
- Never log PII: email, password, ssn, dob, phone, credit_card

### Data access
- Never write raw SQL string concatenation — use named parameters or Criteria API
- All queries go through Spring Data repository interfaces
- Never use `EntityManager.createNativeQuery(String)` with user-provided values

### Code style
- Use Java records for DTOs — immutable by default
- `Optional.orElseThrow(ResourceNotFoundException::new)` — never `Optional.get()`
- Use `RestClient` not `RestTemplate`

### Testing
- Tests must use Testcontainers for database integration — no H2 mocks for repository tests
- Minimum 80% branch coverage (enforced by JaCoCo in `pom.xml` and by the pre-push hook)
- Test method naming: `methodName_scenario_expectedResult`

### Flyway
- Migration files: `V{version}__{PascalCaseDescription}.sql`
- Never modify an existing migration — always add a new one
- Always test migrations run cleanly in Testcontainers before committing

## What the Harness Adds on Top of This File

This `CLAUDE.md` gives the agent the **what** and **why** of the rules.
The `.claude/hooks/` scripts give the harness the **enforcement** — the agent cannot commit code
that violates these rules even if it forgets them.

See [Harness Engineering Pillar Map](#pillar-map) below.

## Pillar Map

| File / Directory | Harness Pillar | What It Does |
|---|---|---|
| `CLAUDE.md` (this file) | Context Engineering (Phase 2) | Soft constraints — project conventions loaded at session start |
| `.claudeignore` | Pillar 3 — Sandboxing | Blocks credentials and build artifacts from agent context |
| `.claude/claude.json` | Pillar 1 — Tool Orchestration | MCP server stubs: GitHub, Jira, read-only Postgres, Slack — each with tool category, SDLC stage, and security notes |
| `.claude/settings.json` | Pillar 1+3 — Tool Orchestration & Sandboxing | Tool allowlist (6 tools), scoped Bash commands, hooks wiring |
| `.claude/hooks/post_tool_use_compile.sh` | Pillar 2 — Feedback Loop | Runs `mvn compile` after every Java file edit, feeds errors back |
| `.claude/hooks/pre_tool_use_guardrail.sh` | Pillar 3+4 — Sandboxing & Guardrails | Blocks destructive bash commands without approval |
| `.claude/hooks/post_tool_use_cost_guard.py` | Pillar 4 — Guardrails | Circuit breaker — stops agent if session cost exceeds $5 |
| `scripts/pre-commit` | Pillar 4 — Guardrails | Hard enforcement: credentials, PII, field injection, coverage |
| `.github/workflows/ai-code-review.yml` | Pillar 2+4 — CI Feedback | AI review agent runs on every PR, blocks on policy violations |
| `scripts/multi_agent_orchestration.py` | Pillar 5 — Multi-Agent | Example of Planner/Explorer/Doer/Reviewer agent pattern via Claude API |
