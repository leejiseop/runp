---
name: spring-boot-review
description: Validate a Spring Boot 4.1 (Java 21) backend API project against a full pre-merge/pre-deploy checklist before submission — architecture layering, JPA/DB safety, validation, security, transactions, testing (H2), Actuator exposure, exception handling, and logging. Use when preparing to open a PR, running a pre-deploy audit, checking code before merge, or when the user mentions 코드 리뷰, 배포 전 점검, PR 체크리스트, 백엔드 리뷰, or wants to verify their Spring Boot service is safe to ship. Also trigger when the user asks about common backend review findings or wants a second pass before merging.
---

# Spring Boot Review Checker

Validate a Spring Boot backend change against the full review checklist before it merges or deploys.

## Why This Matters

A backend defect that passes tests but violates one of these conventions (an entity leaking through the API, a missing `@Transactional`, an exposed Actuator endpoint, a `ddl-auto: update` that silently drifts from Flyway) tends to surface in production, not CI. This skill catches the categories that tests don't.

## How To Use

When invoked, this skill:
1. Reads `build.gradle` and `application*.yml` for configuration issues
2. Scans changed/all `controller/`, `service/`, `repository/`, `domain/` files for violation patterns
3. Checks against the full checklist below (detail in `references/review-checklist.md`)
4. Reports pass/fail per item with `file:line` references

Read the full checklist: `references/review-checklist.md`

## Review Categories

### 1. Architecture / Layering
- [ ] Controllers depend only on services (no `Repository` injected into a `Controller`)
- [ ] No `@Entity` type appears in a controller method signature (param or return)
- [ ] Controllers return `DataResponse<T>` directly, not `ResponseEntity<DataResponse<T>>`; non-200 success has `@ResponseStatus` matching the `StatusCode` in `DataResponse.of`
- [ ] Services take/return DTOs, not raw JPA proxies passed back up

### 2. JPA / Database
- [ ] `spring.jpa.hibernate.ddl-auto` is `validate` or `none` — never `update`/`create-drop` outside `application-test.yml`
- [ ] `spring.jpa.open-in-view` is `false`
- [ ] Every schema change has a matching Flyway migration under `db/migration`
- [ ] No `@Data` (or standalone `@EqualsAndHashCode`/`@ToString`) on any `@Entity`
- [ ] `@ManyToOne`/`@OneToOne` explicitly set `fetch = FetchType.LAZY` unless eager is justified
- [ ] Loops over lazy associations are fetch-joined or `@EntityGraph`'d, not left as N+1
- [ ] Bidirectional associations have a helper method syncing both sides

### 3. Validation
- [ ] Request DTOs carry Bean Validation annotations (`@NotBlank`, `@Email`, `@Size`, ...)
- [ ] Controller methods taking a request body have `@Valid`
- [ ] DB-dependent checks (uniqueness, existence) live in the service and map to `409`, not a custom Bean Validation constraint

### 4. Security
- [ ] New endpoints are covered by `SecurityConfig`'s `authorizeHttpRequests` — nothing falls through to an unintended `permitAll()`
- [ ] Passwords are hashed with `PasswordEncoder` (BCrypt), never stored or logged in plaintext
- [ ] `jwt.secret`, `DB_PASSWORD`, and any other credential come from env vars — grep for hardcoded secrets in `application*.yml` and source
- [ ] `management.endpoints.web.exposure.include` is still `health,info` (or any addition is explicitly authenticated)
- [ ] No raw exception message / stack trace reaches the client outside a local/dev profile

### 5. Transactions
- [ ] Service classes needing DB writes have method-level `@Transactional` (class default `readOnly = true` where used)
- [ ] No self-invocation of a `@Transactional` method from within the same class (proxy bypass)
- [ ] Long-running or external-call logic (HTTP calls, file I/O) is not wrapped inside a DB transaction

### 6. Testing (H2)
- [ ] New service/repository logic has a corresponding `@DataJpaTest` or `@SpringBootTest(webEnvironment = ...)` using `application-test.yml`
- [ ] Tests run Flyway migrations against H2 (`MODE=PostgreSQL`), not `ddl-auto: create-drop`
- [ ] Controller tests use `MockMvc` (or `@SpringBootTest` + `TestRestTemplate`) and cover at least one validation-failure and one not-found/conflict case
- [ ] Tests don't depend on execution order or leak state between `@Test` methods (no shared mutable static state)

### 7. Exception Handling
- [ ] New exception types extend the project's `ApiException` hierarchy (or are mapped explicitly in `ApiExceptionHandler`)
- [ ] `ApiExceptionHandler` returns `ProblemDetail`, not an ad hoc error map
- [ ] Generic `catch (Exception e)` blocks (outside the top-level handler) are not silently swallowing errors

### 8. Logging / Ops
- [ ] No `System.out.println`/`e.printStackTrace()` — use the injected `Logger`
- [ ] No PII, password, or token values in log statements
- [ ] `/actuator/health` still reflects real dependency status (DB, etc.) — not overridden to always return `UP`

## How To Run The Check

```
1. Read build.gradle for dependency/config anomalies (e.g. h2 not test-scoped, missing flyway)
2. Read application.yml / application-test.yml for ddl-auto, open-in-view, actuator exposure
3. Glob for changed files under controller/, service/, repository/, domain/, config/, security/
4. Grep for violation patterns:
   - "@Data" near "@Entity" (same file)
   - Repository types injected into *Controller classes
   - System.out.println( or printStackTrace(
   - ddl-auto: update or ddl-auto: create-drop outside test resources
   - hardcoded password/secret literals in yml or java
   - catch (Exception  blocks that don't rethrow/log
5. Check for missing patterns:
   - @Valid missing on @RequestBody parameters
   - @Transactional missing on service write methods
   - Test file existing for each new service/controller
6. Report results with file:line references
```

## Output Format

For each item, report:
- PASS — requirement met
- FAIL — violation found at `file:line`
- MANUAL — requires manual verification (e.g. "load test the N+1 fix")
- N/A — not applicable to this change

End with a summary: X passed, Y failed, Z need manual verification.
