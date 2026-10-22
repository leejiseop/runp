---
name: spring-boot-scaffold
description: Bootstrap a new Spring Boot 4.1 (Java 21) backend API project with Gradle, Spring Data JPA + PostgreSQL, Flyway migrations, Bean Validation, Spring Security + JWT, Actuator health checks, springdoc-openapi, Lombok, and an H2 in-memory test setup. Use when starting a new backend project, setting up build.gradle, creating the initial package structure, configuring application.yml, or when the user mentions 백엔드 프로젝트 생성, 스프링부트 셋업, gradle 초기설정, 새 API 서버, or wants to scaffold a Spring Boot service. Also trigger when wiring up PostgreSQL, Flyway, JWT auth, or Actuator for the first time.
---

# Spring Boot API Scaffold

Bootstrap and configure Spring Boot 4.1 (Java 21) backend API projects with a consistent, production-ready baseline.

## Reference Files

Read these for full detail before generating project files:
- `references/setup-guide.md` — full build.gradle, application.yml, package layout, Flyway, Docker Compose
- `references/dependency-reference.md` — every dependency, its purpose, and version-catalog setup

## Tech Stack Baseline

| Concern | Choice |
|---|---|
| Language / JVM | Java 21, toolchain-pinned |
| Framework | Spring Boot 4.1.x |
| Build | Gradle (Groovy DSL), wrapper committed |
| DB | PostgreSQL (prod/dev), H2 in-memory (test only) |
| Persistence | Spring Data JPA + Hibernate |
| Migrations | Flyway (never `ddl-auto: update` outside local scratch work) |
| Validation | Jakarta Bean Validation (`spring-boot-starter-validation`) |
| Auth | Spring Security + JWT (stateless resource server style) |
| Docs | springdoc-openapi (Swagger UI at `/swagger-ui.html`) |
| Ops | Spring Boot Actuator (`/actuator/health`, `/actuator/info`) |
| Boilerplate | Lombok |
| Tests | JUnit 5 + `spring-boot-starter-test` + H2 (`@DataJpaTest`, `@SpringBootTest`) |

## Project Creation

```bash
curl https://start.spring.io/starter.zip \
  -d type=gradle-project \
  -d language=java \
  -d bootVersion=4.1.0 \
  -d javaVersion=21 \
  -d packageName=com.example.api \
  -d dependencies=web,data-jpa,postgresql,validation,security,actuator,lombok,flyway \
  -o starter.zip && unzip starter.zip -d my-api
```

Then add `springdoc-openapi-starter-webmvc-ui`, `com.h2database:h2` (test scope), and a JWT library (`io.jsonwebtoken:jjwt-*`) manually — see `references/dependency-reference.md`.

## Package Structure (package-by-layer, one module)

```
src/main/java/com/example/api/
├── ApiApplication.java
├── config/            # SecurityConfig, OpenApiConfig, JacksonConfig, ...
├── controller/         # @RestController, request/response DTOs only
├── service/            # business logic, @Transactional boundaries
├── repository/         # Spring Data JPA interfaces
├── domain/             # @Entity classes
├── dto/                # request/response records
├── exception/           # domain exceptions + @RestControllerAdvice
└── security/            # JWT filter, JwtProvider, UserDetailsService

src/main/resources/
├── application.yml
├── application-local.yml   # gitignored, local secrets
└── db/migration/
    └── V1__init.sql

src/test/java/com/example/api/   # mirrors main package structure
src/test/resources/application-test.yml   # H2 config
```

## application.yml (baseline)

```yaml
spring:
  application:
    name: api
  datasource:
    url: jdbc:postgresql://localhost:5432/api
    username: ${DB_USERNAME:api}
    password: ${DB_PASSWORD:api}
  jpa:
    hibernate:
      ddl-auto: validate   # Flyway owns the schema, Hibernate only validates it
    open-in-view: false     # avoid lazy-loading-in-view / accidental N+1 in templates
  flyway:
    enabled: true
    locations: classpath:db/migration

management:
  endpoints:
    web:
      exposure:
        include: health,info   # do NOT expose more without auth — see spring-boot-policy
  endpoint:
    health:
      show-details: when-authorized

springdoc:
  swagger-ui:
    path: /swagger-ui.html
```

## application-test.yml (H2, used by `@ActiveProfiles("test")`)

```yaml
spring:
  datasource:
    url: jdbc:h2:mem:testdb;MODE=PostgreSQL;DB_CLOSE_DELAY=-1
    driver-class-name: org.h2.Driver
    username: sa
    password:
  jpa:
    hibernate:
      ddl-auto: none
  flyway:
    enabled: true   # run the same migrations against H2 (MODE=PostgreSQL) so tests exercise real schema
```

Run Flyway migrations against H2 in tests rather than `ddl-auto: create-drop` — this catches migration bugs before they hit Postgres. Use `MODE=PostgreSQL` so H2 accepts Postgres-flavored SQL; if a migration uses a Postgres-only feature (e.g. `JSONB`, partial indexes) H2 will reject it — flag that and split into an H2-compatible test migration set only as a last resort.

## Minimal Entity + Migration Pair

```sql
-- db/migration/V1__init.sql
CREATE TABLE members (
    id BIGSERIAL PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now()
);
```

```java
@Entity
@Table(name = "members")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Builder
    public Member(String email, String passwordHash) {
        this.email = email;
        this.passwordHash = passwordHash;
    }
}
```

Never put `@Data` on an `@Entity` — see `spring-boot-api-design` for why (mutable setters on every field, and `@EqualsAndHashCode`/`@ToString` walk JPA proxies and lazy associations, causing `StackOverflowError`s and accidental full-table fetches).

## Security Skeleton (stateless JWT)

```java
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtAuthFilter jwtAuthFilter) throws Exception {
        return http
            .csrf(CsrfConfigurer::disable)               // stateless token API, no cookies
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/actuator/health", "/actuator/info", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                .requestMatchers("/api/auth/**").permitAll()
                .anyRequest().authenticated())
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
            .build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
```

`JwtAuthFilter` and `JwtProvider` (sign/verify, secret from `${JWT_SECRET}` env var, never hardcoded) are detailed in `references/setup-guide.md`.

## Actuator

Only `health` and `info` are exposed by default. Anything more (`env`, `beans`, `heapdump`, ...) must be justified and locked behind authentication — see `spring-boot-policy` before widening `management.endpoints.web.exposure.include`.

## Lombok Setup

```gradle
dependencies {
    compileOnly 'org.projectlombok:lombok'
    annotationProcessor 'org.projectlombok:lombok'
    testCompileOnly 'org.projectlombok:lombok'
    testAnnotationProcessor 'org.projectlombok:lombok'
}
```

Enable annotation processing in your IDE. Prefer `@Getter`, `@Builder`, `@RequiredArgsConstructor` (for constructor injection in services/controllers) over `@Data` anywhere JPA or mutability is involved.

## Local Postgres via Docker Compose

```yaml
# docker-compose.yml
services:
  postgres:
    image: postgres:16
    environment:
      POSTGRES_DB: api
      POSTGRES_USER: api
      POSTGRES_PASSWORD: api
    ports:
      - "5432:5432"
```

## Build & Test Commands

```bash
./gradlew build              # compile + test + package
./gradlew test                # unit + @DataJpaTest/@SpringBootTest (H2, profile=test)
./gradlew bootRun             # run locally against docker-compose Postgres
```

## Checklist Before Handing Off Scaffolded Project

- [ ] `spring.jpa.hibernate.ddl-auto` is `validate` (or `none`), never `update`/`create-drop` outside `application-test.yml`
- [ ] `spring.jpa.open-in-view` is `false`
- [ ] Flyway migration exists for every schema change, applied to both Postgres and the H2 test datasource
- [ ] Secrets (`DB_PASSWORD`, `JWT_SECRET`) come from env vars, not committed files
- [ ] Actuator exposes only `health,info` by default
- [ ] Lombok never combined with `@Data`/`@EqualsAndHashCode`/`@ToString` on an `@Entity`
- [ ] `application-test.yml` uses H2 with `MODE=PostgreSQL` and runs real Flyway migrations
