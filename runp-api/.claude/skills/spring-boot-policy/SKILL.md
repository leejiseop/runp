---
name: spring-boot-policy
description: Check a Spring Boot 4.1 (Java 21) backend API against architecture and security policy — secrets management, Actuator exposure, CORS, SQL injection prevention, JWT handling, Flyway-only schema changes, environment separation, and dependency hygiene. Use when verifying whether a design choice is safe to ship, reviewing a security-sensitive change (auth, secrets, Actuator, external input, raw SQL), or when the user mentions 보안 정책, 아키텍처 정책, 시크릿 관리, or asks "이거 안전해?", "프로덕션에 배포해도 돼?". Also trigger when adding a new external integration, a raw/native query, or a new Actuator endpoint exposure.
---

# Spring Boot Backend Policy Checker

Verify backend design and implementation choices against non-negotiable security and architecture policy for this stack.

## Reference

Read `references/policy-guide.md` for full detail behind each rule below, including code examples.

## Non-Negotiables

### 1. Secrets Management
- No secret (`JWT_SECRET`, `DB_PASSWORD`, API keys) is ever a literal value in a committed file — always `${ENV_VAR}` in `application.yml`.
- `application-local.yml` (or any profile file holding a real local secret) is gitignored.
- Rotating `JWT_SECRET` invalidates all outstanding tokens by design — plan token TTLs (scaffold default: 30 min access / 14 day refresh) accordingly.

### 2. Actuator Exposure
- Default: `management.endpoints.web.exposure.include: health,info` only.
- `health` shows details (`show-details: when-authorized`) only to an authenticated caller, never `always` in a public-facing profile.
- Any additional endpoint (`env`, `beans`, `mappings`, `heapdump`, `threaddump`, `loggers`) requires: (a) a specific operational reason, (b) authentication in front of it, (c) it not being reachable from the public internet without a VPN/internal network boundary.

### 3. SQL Injection Prevention
- Spring Data JPA derived queries and `@Query` with named/positional parameters are safe by construction — use them.
- Never build a native/JPQL query by string-concatenating request input. If a native query is unavoidable, use `:paramName` binding, never `+`.
- Native queries touching Postgres-specific syntax must still be exercised in tests — if H2's `MODE=PostgreSQL` can't run it, that's a signal to isolate the fragment behind a test double or an integration-only test tier, not to skip testing it.

### 4. JWT / Auth
- Access tokens are short-lived (minutes, not days); refresh tokens are longer-lived and stored/rotated separately.
- Tokens are validated on every request via the security filter chain — no endpoint trusts a client-supplied user ID without deriving it from the verified token subject.
- `SecurityConfig`'s `authorizeHttpRequests` uses an explicit allowlist (`permitAll()` on auth/docs/health endpoints) with `anyRequest().authenticated()` as the trailing default — never the reverse.

### 5. Schema Changes — Flyway Only
- Every schema change ships as a new `V{n}__description.sql` migration, reviewed like any other code change.
- `ddl-auto` is never `update`/`create-drop` outside `application-test.yml`. Production schema drift must be impossible to introduce by just running the app.
- Migrations are additive/backward-compatible with the currently-deployed previous version where feasible (expand/contract pattern) so rolling deploys don't break mid-rollout.

### 6. CORS
- CORS origins are an explicit allowlist per environment (`local`, `staging`, `prod`), never `*` combined with `allowCredentials(true)`.
- Configure via a `CorsConfigurationSource` bean referenced from `SecurityConfig`, not `@CrossOrigin` scattered across controllers.

### 7. Environment Separation
- `local` / `test` / `prod` are distinct Spring profiles with distinct config files; `test` never points at a real database.
- Docker Compose Postgres is for local dev only — CI and staging/prod use their own provisioned databases.

### 8. Dependency Hygiene
- Spring Boot version and starter versions come from the Boot BOM (`io.spring.dependency-management`); don't pin individual starter versions unless working around a specific CVE.
- No `SNAPSHOT` or unpinned dynamic (`+`) dependency versions in a deployed build.
- Run `./gradlew dependencies` review before a Boot minor/major upgrade to catch transitive breakage.

### 9. Logging
- No PII, password, or token value in any log statement at any level.
- Structured, leveled logging via SLF4J — never `System.out`.

## Quick Policy Check

When asked "이거 안전해?" / "배포해도 돼?", evaluate the change against:

1. Does it introduce or touch a secret? → Must come from env var, never committed
2. Does it add/widen an Actuator endpoint? → Must be justified + authenticated
3. Does it add a native/raw query? → Must use parameter binding, not string concat
4. Does it touch auth/JWT? → Must go through the existing filter chain, tokens short-lived
5. Does it change the DB schema? → Must be a Flyway migration, not `ddl-auto`
6. Does it add a new client origin? → Must be an explicit CORS allowlist entry, not `*`
7. Does it add a dependency? → Must be BOM-managed or explicitly pinned, no SNAPSHOT

Report: Allowed / Blocked / Conditional (state exactly what's missing).
