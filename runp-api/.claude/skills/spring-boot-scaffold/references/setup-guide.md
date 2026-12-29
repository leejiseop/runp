# Spring Boot Backend Setup Guide

Full reference for bootstrapping a Spring Boot 4.1 (Java 21) API project. Paired with `dependency-reference.md` for the exact dependency list.

## 1. build.gradle

```gradle
plugins {
    id 'java'
    id 'org.springframework.boot' version '4.1.0'
    id 'io.spring.dependency-management' version '1.1.6'
}

group = 'com.example'
version = '0.0.1-SNAPSHOT'

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

configurations {
    compileOnly {
        extendsFrom annotationProcessor
    }
}

repositories {
    mavenCentral()
}

ext {
    springdocVersion = '2.6.0'
    jjwtVersion = '0.12.6'
}

dependencies {
    // Web + validation
    implementation 'org.springframework.boot:spring-boot-starter-web'
    implementation 'org.springframework.boot:spring-boot-starter-validation'

    // Persistence
    implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
    implementation 'org.flywaydb:flyway-core'
    implementation 'org.flywaydb:flyway-database-postgresql'
    runtimeOnly 'org.postgresql:postgresql'

    // Security / JWT
    implementation 'org.springframework.boot:spring-boot-starter-security'
    implementation "io.jsonwebtoken:jjwt-api:${jjwtVersion}"
    runtimeOnly "io.jsonwebtoken:jjwt-impl:${jjwtVersion}"
    runtimeOnly "io.jsonwebtoken:jjwt-jackson:${jjwtVersion}"

    // Ops / docs
    implementation 'org.springframework.boot:spring-boot-starter-actuator'
    implementation "org.springdoc:springdoc-openapi-starter-webmvc-ui:${springdocVersion}"

    // Boilerplate
    compileOnly 'org.projectlombok:lombok'
    annotationProcessor 'org.projectlombok:lombok'

    // Tests
    testImplementation 'org.springframework.boot:spring-boot-starter-test'
    testImplementation 'org.springframework.security:spring-security-test'
    testCompileOnly 'org.projectlombok:lombok'
    testAnnotationProcessor 'org.projectlombok:lombok'
    testRuntimeOnly 'com.h2database:h2'
    testRuntimeOnly 'org.junit.platform:junit-platform-launcher'
}

tasks.named('test') {
    useJUnitPlatform()
    systemProperty 'spring.profiles.active', 'test'
}
```

Prefer a Gradle version catalog (`gradle/libs.versions.toml`) once the project grows past one module — see `dependency-reference.md`.

## 2. Full application.yml (all profiles)

```yaml
# src/main/resources/application.yml
spring:
  application:
    name: api
  datasource:
    url: jdbc:postgresql://localhost:5432/api
    username: ${DB_USERNAME:api}
    password: ${DB_PASSWORD:api}
    hikari:
      maximum-pool-size: 10
  jpa:
    hibernate:
      ddl-auto: validate
    open-in-view: false
    properties:
      hibernate:
        default_batch_fetch_size: 100   # mitigates N+1 on lazy collections
  flyway:
    enabled: true
    locations: classpath:db/migration
    baseline-on-migrate: true

server:
  port: ${PORT:8080}

management:
  endpoints:
    web:
      exposure:
        include: health,info
  endpoint:
    health:
      show-details: when-authorized
      probes:
        enabled: true   # /actuator/health/liveness, /readiness for k8s

springdoc:
  swagger-ui:
    path: /swagger-ui.html
  api-docs:
    path: /v3/api-docs

jwt:
  secret: ${JWT_SECRET}
  access-token-ttl-minutes: 30
  refresh-token-ttl-days: 14

logging:
  level:
    org.hibernate.SQL: ${SQL_LOG_LEVEL:WARN}
```

```yaml
# src/main/resources/application-local.yml (gitignored — local overrides only)
spring:
  datasource:
    password: local-dev-password
jwt:
  secret: local-dev-only-secret-not-for-prod
```

```yaml
# src/test/resources/application-test.yml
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
    enabled: true
jwt:
  secret: test-only-secret-never-used-outside-ci
```

Add `application-local.yml` to `.gitignore`. Never commit a real `JWT_SECRET` or `DB_PASSWORD`.

## 3. JWT Security Detail

```java
@Component
public class JwtProvider {

    private final SecretKey key;
    private final long accessTokenTtlMinutes;

    public JwtProvider(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.access-token-ttl-minutes}") long accessTokenTtlMinutes) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenTtlMinutes = accessTokenTtlMinutes;
    }

    public String createAccessToken(String subject) {
        Instant now = Instant.now();
        return Jwts.builder()
            .subject(subject)
            .issuedAt(Date.from(now))
            .expiration(Date.from(now.plus(accessTokenTtlMinutes, ChronoUnit.MINUTES)))
            .signWith(key)
            .compact();
    }

    public String extractSubject(String token) {
        return Jwts.parser().verifyWith(key).build()
            .parseSignedClaims(token).getPayload().getSubject();
    }
}
```

```java
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtProvider jwtProvider;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            try {
                String subject = jwtProvider.extractSubject(header.substring(7));
                var auth = new UsernamePasswordAuthenticationToken(subject, null, List.of());
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (JwtException e) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
```

`jwt.secret` must be a high-entropy value from an env var / secrets manager in every real environment — `references` in `spring-boot-policy` covers rotation and storage rules.

## 4. Flyway Migration Conventions

- File naming: `V{version}__{description}.sql`, e.g. `V2__add_orders_table.sql`
- Never edit an already-applied migration — write a new one
- One logical schema change per migration
- Test the same migration set against H2 (`MODE=PostgreSQL`) in CI before it touches real Postgres

## 5. Docker Compose for Local Dev

```yaml
services:
  postgres:
    image: postgres:16
    environment:
      POSTGRES_DB: api
      POSTGRES_USER: api
      POSTGRES_PASSWORD: api
    ports:
      - "5432:5432"
    volumes:
      - pgdata:/var/lib/postgresql/data
volumes:
  pgdata:
```

```bash
docker compose up -d
./gradlew bootRun --args='--spring.profiles.active=local'
```

## 6. Build & Test Commands

```bash
./gradlew build                          # compile, test, package
./gradlew test                            # runs against H2, profile=test
./gradlew test --tests "*MemberServiceTest"
./gradlew bootRun                         # run locally, profile=default+local
./gradlew bootJar                         # produce the executable jar
```
