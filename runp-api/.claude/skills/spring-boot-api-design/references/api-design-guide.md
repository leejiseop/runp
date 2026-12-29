# API Design Guide

Deeper reference for `spring-boot-api-design`. Read this when a pattern in `SKILL.md` needs more detail than the summary gives.

## 1. Exception Hierarchy

Base a small hierarchy on a common unchecked type so `ApiExceptionHandler` can catch broad categories without a handler per exception:

```java
public abstract class ApiException extends RuntimeException {
    protected ApiException(String message) { super(message); }
}

public class NotFoundException extends ApiException {
    public NotFoundException(String message) { super(message); }
}

public class ConflictException extends ApiException {
    public ConflictException(String message) { super(message); }
}

public class MemberNotFoundException extends NotFoundException {
    public MemberNotFoundException(Long id) { super("Member not found: " + id); }
}
```

```java
@ExceptionHandler(NotFoundException.class)
public ProblemDetail handleNotFound(NotFoundException ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
}

@ExceptionHandler(ConflictException.class)
public ProblemDetail handleConflict(ConflictException ex) {
    return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
}

@ExceptionHandler(Exception.class)
public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
    log.error("Unhandled exception on {}", request.getRequestURI(), ex);
    return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error");
}
```

The catch-all `Exception` handler logs full detail server-side but returns a generic `detail` to the client — never leak `ex.getMessage()` from an unclassified exception, it may contain internal state (SQL, file paths, stack info).

## 2. DTO Mapping at Scale

For simple entities, a static `from(Entity)` on the response record is enough (see `SKILL.md`). Once a DTO aggregates multiple entities or the mapping has real logic, introduce a dedicated mapper rather than growing the factory method:

```java
@Component
public class OrderMapper {
    public OrderResponse toResponse(Order order) {
        return new OrderResponse(
            order.getId(),
            order.getItems().stream().map(this::toItem).toList(),
            order.getTotalAmount()
        );
    }

    private OrderItemResponse toItem(OrderItem item) { ... }
}
```

Avoid MapStruct/ModelMapper unless the project already has many entities with wide, mechanical field-for-field mappings — for a handful of DTOs, a hand-written mapper is more debuggable and doesn't hide a lazy-loading N+1 inside generated code.

## 3. Pagination & Sorting Detail

```java
@GetMapping
public Page<OrderResponse> list(
        @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable,
        @RequestParam(required = false) OrderStatus status) {
    return orderService.list(status, pageable);
}
```

- Cap the max page size server-side (`spring.data.web.pageable.max-page-size`) so a client can't request `size=1000000`.
- Whitelist sortable fields in the service layer if `sort` is client-supplied — an unchecked `Sort` param can be used to sort on a column that isn't indexed, or doesn't exist, causing a runtime error or a full table scan.

## 4. Entity Relationship Pitfalls

### Bidirectional associations
```java
@Entity
public class Order {
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderItem> items = new ArrayList<>();

    public void addItem(OrderItem item) {
        items.add(item);
        item.assignOrder(this);   // keep both sides in sync — don't rely on JPA to do it
    }
}
```
Always provide a helper method that updates both sides of a bidirectional association. Setting only one side silently desyncs the in-memory graph until the next reload.

### equals/hashCode on entities
Don't use Lombok's `@EqualsAndHashCode` on entities at all. If equality is needed (e.g. for a `Set<Entity>`), implement it manually against the business/natural key, or the entity ID with a null-safe, non-`getClass()`-based check to survive Hibernate proxies:

```java
@Override
public boolean equals(Object o) {
    if (this == o) return true;
    if (!(o instanceof Member other)) return false;
    return id != null && id.equals(other.id);
}

@Override
public int hashCode() {
    return getClass().hashCode();
}
```

### N+1 fixes, in order of preference
1. `JOIN FETCH` in a JPQL query for a known, specific access pattern.
2. `@EntityGraph(attributePaths = {"items"})` on the repository method when multiple call sites need the same fetch shape.
3. `hibernate.default_batch_fetch_size` as a blanket safety net (already configured in the scaffold) — turns N+1 into N/batch_size+1, not a fix but a mitigation for cases 1/2 miss.

## 5. Validation Beyond Bean Validation

Cross-field or DB-dependent validation (uniqueness, referential checks) belongs in the service, not a custom `@Constraint` that hits the database from inside Bean Validation:

```java
@Transactional
public MemberResponse create(CreateMemberRequest request) {
    if (memberRepository.existsByEmail(request.email())) {
        throw new DuplicateEmailException(request.email());   // 409, not a 400 validation error
    }
    ...
}
```

Bean Validation (`@NotBlank`, `@Email`, `@Size`, ...) is for shape/format checks that don't need the database. Anything that requires a query belongs in the service and maps to `409 Conflict`, not `400 Bad Request`.

## 6. OpenAPI Config Bean

```java
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI apiInfo() {
        return new OpenAPI()
            .info(new Info().title("API").version("v1"))
            .components(new Components().addSecuritySchemes("bearer-jwt",
                new SecurityScheme()
                    .type(SecurityScheme.Type.HTTP)
                    .scheme("bearer")
                    .bearerFormat("JWT")))
            .addSecurityItem(new SecurityRequirement().addList("bearer-jwt"));
    }
}
```

This makes Swagger UI show an "Authorize" button so authenticated endpoints can be exercised interactively during review.

## 7. Versioning

Default to no version prefix (`/api/members`) until a breaking change is unavoidable. When it happens, version the URI path (`/api/v2/members`), keep `v1` alive on a deprecation timeline, and note the sunset date in the `@Operation` description — don't version via custom headers or content negotiation unless the client base already expects that pattern.
