---
name: spring-boot-api-design
description: Design and implement REST API endpoints for a Spring Boot 4.1 (Java 21) backend — controller/service/repository layering, request/response DTOs, Bean Validation, JPA entity modeling, transaction boundaries, error responses, pagination, and OpenAPI documentation. Use when adding or changing a REST endpoint, designing a DTO, writing a JPA entity or repository, defining exception handling, or when the user mentions API 설계, 엔드포인트 추가, DTO, 컨트롤러/서비스 분리, 트랜잭션 경계, or asks how a new resource should be structured. Also trigger when reviewing whether an entity is leaking through the API layer or a query risks N+1.
---

# Spring Boot API Design

Design REST endpoints that follow a consistent layering, validation, and error-handling contract across the codebase.

## Reference

Read `references/api-design-guide.md` for the full pattern catalog (DTO mapping, exception hierarchy, pagination, OpenAPI annotations, entity relationship pitfalls).

## Layering (strict, one direction)

```
Controller  →  Service  →  Repository  →  Entity
   (DTO in/out)   (@Transactional)   (Spring Data JPA)
```

- **Controller**: HTTP concerns only — routing, request/response DTOs, `@Valid`. No business logic, no direct repository access.
- **Service**: business logic, transaction boundaries (`@Transactional`), orchestrates repositories. Takes/returns DTOs or domain values — not raw JPA proxies leaking into the controller.
- **Repository**: `interface XRepository extends JpaRepository<X, Long>` — query methods or `@Query`, nothing else.
- **Entity**: persistence model only. **Never returned directly from a controller** — always map to a response DTO.

## DTOs — Java records

```java
public record CreateMemberRequest(
    @NotBlank @Email String email,
    @NotBlank @Size(min = 8, max = 72) String password
) {}

public record MemberResponse(Long id, String email, Instant createdAt) {

    public static MemberResponse from(Member member) {
        return new MemberResponse(member.getId(), member.getEmail(), member.getCreatedAt());
    }
}
```

Rules:
- Request/response DTOs are `record`s — immutable, no Lombok needed on them.
- Validation annotations live on the request DTO, not re-checked manually in the service.
- Response DTOs have a static `from(Entity)` factory (or a mapper class once there are >2 fields to transform) — never serialize an `@Entity` with Jackson.

## Controller — response envelope

Every success response uses the project envelope `DataResponse<T>` (`com.runb.api.response`), which serializes to `{ "code", "message", "data" }`. Controllers **return `DataResponse` directly — never wrap it in `ResponseEntity`.**

```java
@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    // 201: @ResponseStatus sets the HTTP status, StatusCode.CREATED sets the body code — keep both in sync
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<MemberResponse> create(@Valid @RequestBody CreateMemberRequest request) {
        return DataResponse.of(StatusCode.CREATED, memberService.create(request));
    }

    // 200: no annotation, DataResponse.of(data)
    @GetMapping("/{id}")
    public DataResponse<MemberResponse> get(@PathVariable Long id) {
        return DataResponse.of(memberService.get(id));
    }

    @GetMapping
    public DataResponse<Page<MemberResponse>> list(@PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return DataResponse.of(memberService.list(pageable));
    }

    // 204: no body by HTTP spec, so return void
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        memberService.delete(id);
    }
}
```

Rules:
- **200 OK** → no annotation, `return DataResponse.of(data);`
- **Any other success status** (201, 202, ...) → `@ResponseStatus(HttpStatus.X)` on the method **and** `DataResponse.of(StatusCode.X, data)`. Spring does not read the body's `code`, so `DataResponse.of(StatusCode.CREATED, ...)` alone still sends HTTP 200 — the annotation is what changes the status line, and the two must name the same code.
- **204 No Content** → `@ResponseStatus(HttpStatus.NO_CONTENT)` + `void` return.
- `ResponseEntity` in a controller only when the response needs headers set at runtime (e.g. `Location`, `Content-Disposition` for a file download) or the status is decided at runtime. Say why in a comment when you use it.
- Error responses are not built in controllers — throw the matching exception (`BadRequestException`, `NotFoundException`, ...) and let `GlobalExceptionHandler` map it. The handler keeps `ResponseEntity<StatusResponse>` because the status differs per exception.

## Service — transaction boundaries

```java
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)   // default: read-only unless overridden
public class MemberService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public MemberResponse create(CreateMemberRequest request) {
        if (memberRepository.existsByEmail(request.email())) {
            throw new DuplicateEmailException(request.email());
        }
        Member member = Member.builder()
            .email(request.email())
            .passwordHash(passwordEncoder.encode(request.password()))
            .build();
        return MemberResponse.from(memberRepository.save(member));
    }

    public MemberResponse get(Long id) {
        return memberRepository.findById(id)
            .map(MemberResponse::from)
            .orElseThrow(() -> new MemberNotFoundException(id));
    }

    public Page<MemberResponse> list(Pageable pageable) {
        return memberRepository.findAll(pageable).map(MemberResponse::from);
    }
}
```

- Class-level `@Transactional(readOnly = true)`, method-level `@Transactional` override for writes — cheaper for Hibernate (no dirty-checking flush cycle) and makes read/write boundaries explicit at a glance.
- Never call another `@Transactional` method on `this` expecting a new transaction (self-invocation bypasses the proxy) — inject a collaborator instead.

## Error Handling — `ProblemDetail` (RFC 9457)

```java
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(MemberNotFoundException.class)
    public ProblemDetail handleNotFound(MemberNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(DuplicateEmailException.class)
    public ProblemDetail handleConflict(DuplicateEmailException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setDetail("Validation failed");
        problem.setProperty("errors", ex.getBindingResult().getFieldErrors().stream()
            .map(e -> Map.of("field", e.getField(), "message", e.getDefaultMessage()))
            .toList());
        return problem;
    }
}
```

Use `ProblemDetail` (built into Spring, no extra dependency) instead of a hand-rolled error envelope — it's a stable JSON shape (`type`, `title`, `status`, `detail`, `instance`) clients can rely on, and `setProperty` extends it for field-level validation errors. Never let a raw `Exception` stack trace reach the client in a non-local profile.

## JPA Entity Rules

- **Never `@Data` on an `@Entity`.** Use `@Getter` + a protected/private no-args constructor + `@Builder` via an all-args constructor. `@Data` generates `@EqualsAndHashCode`/`@ToString` that walk lazy associations and mutable setters on managed fields — both are footguns on managed entities.
- `@ManyToOne`/`@OneToOne` default to `FetchType.EAGER` — explicitly set `fetch = FetchType.LAZY` unless you have a specific reason not to.
- `@OneToMany`/`@ManyToMany` are `LAZY` by default — keep them that way; fetch what you need with `@EntityGraph` or a JPQL `JOIN FETCH`, not by widening the default fetch type.
- Avoid N+1: for any loop that touches a lazy association, either fetch-join it up front or set `hibernate.default_batch_fetch_size` (already set in scaffold's `application.yml`) as a safety net — batching is a mitigation, fetch-joining the known access pattern is the fix.
- `spring.jpa.open-in-view: false` (set in scaffold) means lazy associations are unreachable outside the service's transaction — design DTO mapping accordingly, don't rely on the view layer to trigger lazy loads.

## Pagination

Accept `Pageable` in the controller (`@PageableDefault` for sane defaults), return `Page<ResponseDto>` mapped with `.map(...)` — never return a raw `List` for a collection endpoint that can grow unbounded.

## OpenAPI Documentation

```java
@Operation(summary = "Create a member", description = "Registers a new member with email + password.")
@ApiResponses({
    @ApiResponse(responseCode = "201", description = "Created"),
    @ApiResponse(responseCode = "409", description = "Email already registered")
})
@PostMapping
@ResponseStatus(HttpStatus.CREATED)
public DataResponse<MemberResponse> create(@Valid @RequestBody CreateMemberRequest request) { ... }
```

Every public controller method gets a `@Operation` summary at minimum. Non-2xx responses that matter to a client integrator get an explicit `@ApiResponse`.

## Naming & HTTP Conventions

- Resource paths: plural nouns, no verbs — `/api/members`, `/api/orders/{id}/items`
- `POST` → 201 + body of created resource; `GET` → 200; `PUT`/`PATCH` → 200; `DELETE` → 204 (see Controller rules for how each is written)
- Query params for filtering/sorting/paging, never for identifying a specific resource
- Idempotency: `PUT` and `DELETE` must be safe to retry; if `POST` needs retry-safety (e.g. payment creation), require an `Idempotency-Key` header

## Checklist Before Merging an Endpoint

- [ ] Controller takes/returns DTOs only, never an `@Entity`
- [ ] Controller returns `DataResponse<T>` directly (no `ResponseEntity` wrapper); non-200 success has `@ResponseStatus` matching the `StatusCode` passed to `DataResponse.of`
- [ ] Request DTO has Bean Validation annotations; controller method has `@Valid`
- [ ] Service method has the correct `@Transactional` boundary (read-only default, explicit write override)
- [ ] New/changed exceptions are mapped in `ApiExceptionHandler` → `ProblemDetail`
- [ ] Collection endpoints are paginated (`Pageable` in, `Page<Dto>` out)
- [ ] Lazy associations touched in a loop are fetch-joined or `@EntityGraph`'d, not left to N+1
- [ ] `@Operation`/`@ApiResponse` documented for the endpoint
- [ ] No `@Data` on any touched `@Entity`
