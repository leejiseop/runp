# Dependency Reference

Every dependency used in the baseline stack, why it's there, and how to pin it via a Gradle version catalog.

## Core

| Dependency | Purpose |
|---|---|
| `spring-boot-starter-web` | REST controllers, embedded Tomcat, Jackson |
| `spring-boot-starter-validation` | Jakarta Bean Validation (`@Valid`, `@NotNull`, `@Size`, ...) |
| `spring-boot-starter-data-jpa` | Spring Data JPA repositories, Hibernate |
| `org.postgresql:postgresql` | JDBC driver, `runtimeOnly` |
| `org.flywaydb:flyway-core` + `flyway-database-postgresql` | Schema migrations (Postgres dialect support is a separate artifact since Flyway 10) |

## Security

| Dependency | Purpose |
|---|---|
| `spring-boot-starter-security` | `SecurityFilterChain`, `PasswordEncoder`, method security |
| `io.jsonwebtoken:jjwt-api` / `jjwt-impl` / `jjwt-jackson` | JWT issuing/parsing. `jjwt-impl` and `jjwt-jackson` are `runtimeOnly` — code only depends on `jjwt-api` |
| `spring-security-test` | `testImplementation`, gives `@WithMockUser` and `SecurityMockMvcRequestPostProcessors` for controller tests |

## Ops / Docs

| Dependency | Purpose |
|---|---|
| `spring-boot-starter-actuator` | `/actuator/health`, `/actuator/info`, readiness/liveness probes |
| `org.springdoc:springdoc-openapi-starter-webmvc-ui` | Generates OpenAPI 3 spec + Swagger UI from controllers/DTOs |

## Boilerplate

| Dependency | Purpose |
|---|---|
| `org.projectlombok:lombok` | `compileOnly` + `annotationProcessor`; getters/builders/constructors without boilerplate |

## Test-only

| Dependency | Purpose |
|---|---|
| `spring-boot-starter-test` | JUnit 5, AssertJ, Mockito, `MockMvc`, `@SpringBootTest` |
| `com.h2database:h2` | `testRuntimeOnly`; in-memory DB for `@DataJpaTest`/`@SpringBootTest`, run in `MODE=PostgreSQL` |
| `org.junit.platform:junit-platform-launcher` | `testRuntimeOnly`; required by Gradle's JUnit Platform test runner |

## Version Catalog (`gradle/libs.versions.toml`)

Adopt this once the project has more than one Gradle module, or once you want dependency versions reviewed in one diff:

```toml
[versions]
springBoot = "4.1.0"
springDependencyManagement = "1.1.6"
springdoc = "2.6.0"
jjwt = "0.12.6"

[libraries]
jjwt-api = { module = "io.jsonwebtoken:jjwt-api", version.ref = "jjwt" }
jjwt-impl = { module = "io.jsonwebtoken:jjwt-impl", version.ref = "jjwt" }
jjwt-jackson = { module = "io.jsonwebtoken:jjwt-jackson", version.ref = "jjwt" }
springdoc-openapi = { module = "org.springdoc:springdoc-openapi-starter-webmvc-ui", version.ref = "springdoc" }

[plugins]
spring-boot = { id = "org.springframework.boot", version.ref = "springBoot" }
spring-dependency-management = { id = "io.spring.dependency-management", version.ref = "springDependencyManagement" }
```

## Notes on Versioning

- `spring-boot-starter-*` and `flyway-*` versions are managed transitively by the Spring Boot BOM (`io.spring.dependency-management` plugin) — don't hardcode their versions individually, only the Boot version.
- Pin `springdoc-openapi` and `jjwt` explicitly; they're not covered by the Boot BOM.
- Run `./gradlew dependencies --configuration compileClasspath` before upgrading Boot minor versions to catch transitive conflicts early.
