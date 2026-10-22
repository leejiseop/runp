# Backend Architecture & Security Policy Guide

Full detail behind `spring-boot-policy/SKILL.md`.

## 1. Secrets Management

```yaml
# WRONG — application.yml, committed to git
jwt:
  secret: my-super-secret-key-123

# RIGHT
jwt:
  secret: ${JWT_SECRET}
```

- Local dev: `application-local.yml` (gitignored) or a `.env` loaded by the run configuration — never the base `application.yml`.
- CI/staging/prod: injected via the deployment platform's secret store (env vars, mounted secret files, or a secrets manager) — Claude/an agent should never be asked to generate or place a real production secret value in a file.
- If a secret is ever accidentally committed, treat it as compromised: rotate it, don't just delete the line in a follow-up commit (git history retains it).

## 2. Actuator Exposure

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info
  endpoint:
    health:
      show-details: when-authorized
```

Why each commonly-requested extra endpoint is risky if exposed without auth:

| Endpoint | Risk if public |
|---|---|
| `env` | Dumps resolved environment properties — often includes secrets pulled from env vars |
| `beans` | Full Spring context bean graph — reveals internal architecture, package structure |
| `heapdump` | Full JVM heap snapshot — can contain in-memory secrets, session data, PII |
| `threaddump` | Stack traces of all threads — reveals internal logic, occasionally request data |
| `mappings` | Full list of every route + handler — a complete API surface map for an attacker |
| `loggers` | Lets a caller change log levels at runtime — minor, but still an unauthenticated write |

If any of these are genuinely needed operationally, put them behind the same JWT auth as the rest of the API (or better, a separate internal-only management port / network policy), never on the public listener unauthenticated.

## 3. SQL Injection Prevention

```java
// SAFE — Spring Data derived query
Optional<Member> findByEmail(String email);

// SAFE — @Query with named parameter binding
@Query("SELECT m FROM Member m WHERE m.email = :email AND m.createdAt > :since")
List<Member> findRecentByEmail(@Param("email") String email, @Param("since") Instant since);

// UNSAFE — never do this
@Query(value = "SELECT * FROM members WHERE email = '" + email + "'", nativeQuery = true)
```

Even with JPQL (not native SQL), string concatenation of request-controlled input into a query string is unsafe — always bind via `:param` / `?1` positional syntax, letting Hibernate/JDBC handle escaping.

## 4. JWT / Auth Detail

- **Access token**: short TTL (15–30 min), sent as `Authorization: Bearer <token>`, validated on every request by `JwtAuthFilter`.
- **Refresh token**: longer TTL (days–weeks), used only against a dedicated `/api/auth/refresh` endpoint, ideally stored server-side (or as an httpOnly cookie) so it can be revoked — a stolen access token expires on its own; a stolen refresh token needs to be revocable.
- Never derive "who is making this request" from a client-supplied field (`X-User-Id` header, request body field) — always from `SecurityContextHolder`'s authentication, populated from the verified JWT subject.
- Signing key: HMAC (`HS256`) is fine for a single-service backend with a shared secret; move to asymmetric (`RS256`) only once multiple services need to verify tokens they didn't issue.

## 5. Flyway-Only Schema Changes

**Expand/contract pattern** for zero-downtime rolling deploys:
1. **Expand**: add the new column/table nullable or with a default — old app code and new app code both still work.
2. **Migrate**: backfill data, ship app code that writes to both old and new shape if needed.
3. **Contract**: once all instances run the new code, a later migration drops the old column/constraint.

Doing a breaking rename or `NOT NULL` addition in a single migration deployed alongside new app code risks a window where the old (still-running) app instance fails against the new schema.

## 6. CORS

```java
@Bean
public CorsConfigurationSource corsConfigurationSource(@Value("${cors.allowed-origins}") List<String> allowedOrigins) {
    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(allowedOrigins);   // explicit list per environment, from config
    config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
    config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
    config.setAllowCredentials(true);
    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/api/**", config);
    return source;
}
```

Wire this bean into `SecurityConfig` via `.cors(cors -> cors.configurationSource(corsConfigurationSource))`. `allowedOrigins: ["*"]` combined with `allowCredentials(true)` is rejected by browsers anyway (and is a bad idea even where it isn't) — keep the origin list explicit and environment-specific.

## 7. Environment Separation

| Profile | DB | Purpose |
|---|---|---|
| `test` | H2 in-memory (`MODE=PostgreSQL`) | Unit/integration tests, CI |
| `local` | Docker Compose Postgres | Developer machine |
| `staging`/`prod` | Managed Postgres instance | Real traffic |

Never point `test` at a real database, and never let a `local` Docker Compose Postgres be reachable from CI or another developer's machine (bind to `127.0.0.1`, not `0.0.0.0`, if the host firewall doesn't already handle it).

## 8. Dependency Hygiene

```bash
./gradlew dependencies --configuration compileClasspath > before.txt
# bump spring boot version in build.gradle
./gradlew dependencies --configuration compileClasspath > after.txt
diff before.txt after.txt
```

Review transitive version changes on every Boot upgrade, especially for security-relevant libraries (Jackson, Spring Security itself). Don't leave a dependency on a version with a known CVE just because "it still compiles."

## 9. Logging

```java
// WRONG
log.info("Login attempt: email={}, password={}", email, password);

// RIGHT
log.info("Login attempt: email={}", email);
```

If a field could plausibly be a credential, token, or personally-identifying beyond an internal ID, don't log its value — log presence/absence or a hashed/truncated form if correlation is genuinely needed for debugging.
