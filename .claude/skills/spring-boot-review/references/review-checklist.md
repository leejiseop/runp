# Spring Boot Backend Review Checklist

Full detail behind `spring-boot-review/SKILL.md`. Use this when a category needs more than the summary checklist gives.

## 1. Architecture / Layering

**Rule**: `Controller → Service → Repository → Entity`, one direction, DTOs cross the controller boundary.

Grep to find violations:
```bash
grep -rn "Repository " src/main/java --include=*Controller.java   # repository injected straight into a controller
grep -rn "public .*Entity " src/main/java --include=*Controller.java   # entity type in a controller signature
grep -rn "ResponseEntity" src/main/java --include=*Controller.java    # envelope wrapped in ResponseEntity (allowed only for runtime headers/status, with a comment)
grep -rn "StatusCode\.\(CREATED\|ACCEPTED\)" src/main/java --include=*Controller.java   # each hit needs a matching @ResponseStatus on the method
```

**Response rule**: controllers return `DataResponse<T>` directly. 200 → `DataResponse.of(data)` with no annotation; other success codes → `@ResponseStatus(HttpStatus.X)` + `DataResponse.of(StatusCode.X, data)`; 204 → `@ResponseStatus(HttpStatus.NO_CONTENT)` + `void`. `DataResponse.of(StatusCode.CREATED, ...)` without `@ResponseStatus` is a FAIL: the body says 201 but the HTTP status line is still 200.

Why it matters: once a controller returns an `@Entity` directly, Jackson serializes whatever Hibernate proxy state happens to be loaded at that moment — lazy fields either throw `LazyInitializationException` (if `open-in-view: false`, correctly) or silently trigger extra queries (if `open-in-view: true`). Either way the API's response shape is now coupled to the persistence model and can change without anyone touching the controller.

## 2. JPA / Database

| Check | Why |
|---|---|
| `ddl-auto: validate` or `none` in every non-test profile | `update` lets Hibernate silently alter the live schema outside of a reviewed migration; `create-drop` destroys data on restart |
| `open-in-view: false` | Prevents lazy-loading (and N+1) from happening invisibly inside view/serialization rather than the transactional service layer |
| Migration exists for every schema change | Flyway is the source of truth for schema history — an entity field with no matching column addition means `ddl-auto: validate` will fail fast, which is the point |
| No `@Data` on `@Entity` | See `spring-boot-api-design/references/api-design-guide.md` §4 — `@EqualsAndHashCode`/`@ToString` on entities walk lazy associations and can `StackOverflowError` on bidirectional relations, or trigger full-table fetches |
| Explicit `fetch = FetchType.LAZY` on `@ManyToOne`/`@OneToOne` | Default is `EAGER`; an eager to-one association fetched inside a `findAll()` becomes an accidental join or an extra query per row |
| Fetch-joins/`@EntityGraph` for known loop access patterns | See N+1 discussion in `spring-boot-api-design` |

Grep to find violations:
```bash
grep -rln "@Data" src/main/java/**/domain/*.java
grep -rn "ddl-auto: update\|ddl-auto: create-drop" src/main/resources/application.yml src/main/resources/application-*.yml
grep -rln "@ManyToOne\|@OneToOne" src/main/java --include=*.java | xargs grep -L "FetchType.LAZY"
```

## 3. Validation

- Bean Validation annotations belong on the **request DTO**, checked via `@Valid` in the controller — not re-validated manually in the service.
- DB-backed checks (email uniqueness, referenced-entity existence) belong in the **service**, mapped to `409 Conflict`. A custom `@Constraint` that queries the database inside Bean Validation couples validation timing to transaction state in surprising ways and is hard to test in isolation.

Grep to find violations:
```bash
grep -rln "@RequestBody" src/main/java --include=*Controller.java | xargs grep -L "@Valid"
```

## 4. Security

| Check | Why |
|---|---|
| Every endpoint covered explicitly in `authorizeHttpRequests` | Spring Security defaults unmatched requests to the last matching rule — a broad `anyRequest().authenticated()` at the end is the safety net, but new `permitAll()` matchers should be reviewed individually |
| Passwords hashed via `PasswordEncoder` | Never store or log plaintext credentials |
| Secrets from env vars, not literals | `application.yml` is committed to source control; a literal `jwt.secret: ...` or DB password there is a leaked credential the moment the repo is cloned |
| Actuator exposure stays `health,info` | `env`, `beans`, `heapdump`, `threaddump`, `mappings` etc. can leak env vars (including secrets), full bean graphs, or heap contents — only widen with authentication in front and a specific reason |
| No raw exception detail to the client | Stack traces can reveal package structure, SQL, file paths — useful to an attacker, not to a legitimate client |

Grep to find violations:
```bash
grep -rn "password:\|secret:" src/main/resources/application.yml   # should reference ${ENV_VAR}, not a literal
grep -rn "exposure:" -A2 src/main/resources/application.yml
```

## 5. Transactions

- Default `@Transactional(readOnly = true)` at class level for services, override per write method — `readOnly` skips Hibernate's dirty-checking flush, a real cost saving on read-heavy services.
- Self-invocation (`this.someTransactionalMethod()` from within the same class) bypasses the Spring AOP proxy — the nested call runs without its own transaction. Extract to a separate bean if a genuinely independent transaction is needed.
- Don't wrap slow I/O (outbound HTTP calls, file uploads) inside a `@Transactional` method — it holds a DB connection/lock for the duration of the slow call.

## 6. Testing (H2)

- `@DataJpaTest` for repository-level tests — boots just the JPA slice, uses `application-test.yml`'s H2 datasource.
- `@SpringBootTest(webEnvironment = WebEnvironment.MOCK) + @AutoConfigureMockMvc` for controller-level tests exercising the full filter chain (including `JwtAuthFilter`).
- Migrations must run against H2 the same way they run against Postgres (`spring.flyway.enabled: true`, `MODE=PostgreSQL` on the H2 URL) — a test suite using `ddl-auto: create-drop` instead means migrations are never actually tested.
- Every new/changed service method covers: happy path, one validation-failure path, one not-found/conflict path.

Example:
```java
@DataJpaTest
@ActiveProfiles("test")
class MemberRepositoryTest {

    @Autowired MemberRepository memberRepository;

    @Test
    void existsByEmail_returnsTrueAfterSave() {
        memberRepository.save(Member.builder().email("a@b.com").passwordHash("x").build());
        assertThat(memberRepository.existsByEmail("a@b.com")).isTrue();
    }
}
```

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MemberControllerTest {

    @Autowired MockMvc mockMvc;

    @Test
    void create_withInvalidEmail_returns400() throws Exception {
        mockMvc.perform(post("/api/members")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":"not-an-email","password":"password123"}
                """))
            .andExpect(status().isBadRequest());
    }
}
```

## 7. Exception Handling

- All custom exceptions extend a shared `ApiException` base (or are individually mapped) so `ApiExceptionHandler` can't miss one silently and fall through to a raw 500.
- The `@RestControllerAdvice` returns `ProblemDetail`, never a hand-rolled `Map<String,Object>` — keeps the error shape consistent across the whole API.
- A `catch (Exception e)` anywhere other than the top-level handler needs a reason in review: is it rethrowing, wrapping, or genuinely handling? Silent swallowing hides bugs.

## 8. Logging / Ops

- `Logger` (SLF4J, via Lombok `@Slf4j`) not `System.out`/`System.err` — structured, level-controlled, captured by whatever log aggregation the deploy target uses.
- Never log a password, JWT, or full request body that might contain PII — log identifiers (`memberId`), not payloads.
- `/actuator/health` should reflect real downstream state (DB connectivity via the built-in `DataSourceHealthIndicator`) — don't override it to a static `UP`, that defeats its purpose for readiness probes.

## Output Format

PASS / FAIL (`file:line`) / MANUAL / N/A per item, ending with a pass/fail/manual count summary.
