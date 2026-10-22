# Spring Boot Backend Claude Skills

> Claude Code skills for building Spring Boot 4.1 (Java 21) backend APIs. Scaffold, design, review, and secure — with sensible defaults baked in.

[한국어](#한국어) | [English](#english)

---

## 한국어

### Spring Boot 백엔드 API 개발을 위한 Claude Code 스킬 모음

Spring Boot 4.1 (Java 21) + Gradle 기반 백엔드 API를 Claude Code로 개발할 때 사용하는 스킬 4종입니다. 레이어드 아키텍처, JPA/DB 안전 수칙, 보안 정책 준수를 AI가 자동으로 도와줍니다.

### 기술 스택

- Spring Boot 4.1 (Java 21), Gradle
- PostgreSQL + Spring Data JPA, Flyway 마이그레이션
- Bean Validation, Spring Boot Actuator(헬스체크), Lombok
- Spring Security + JWT
- springdoc-openapi (Swagger UI)
- 테스트: 인메모리 H2 (`MODE=PostgreSQL`)

### 스킬 목록

| 스킬 | 용도 |
|------|------|
| **spring-boot-scaffold** | 새 프로젝트 초기설정. build.gradle, application.yml, 패키지 구조, Flyway, Security, Actuator |
| **spring-boot-api-design** | REST 엔드포인트 설계. 컨트롤러/서비스/리포지토리 분리, DTO, 검증, 트랜잭션, 예외 처리, N+1 방지 |
| **spring-boot-review** | PR/배포 전 체크리스트 전항목 자동 검증. 아키텍처/JPA/보안/테스트 항목 점검 |
| **spring-boot-policy** | 아키텍처/보안 정책 대조. 시크릿 관리, Actuator 노출, SQL 인젝션, CORS, 스키마 변경 정책 |

### 설치 방법

스킬 폴더를 `~/.claude/skills/`에 복사하세요:

```bash
git clone <this-repo-url>
cp -r spring-boot-* ~/.claude/skills/
```

Claude Code를 재시작하면 자동으로 인식됩니다.

### 사용 방법

Claude Code에서 자연스럽게 대화하면 자동 트리거됩니다:

```
"새 백엔드 프로젝트 만들어줘"           → spring-boot-scaffold
"주문 조회 API 엔드포인트 추가해줘"      → spring-boot-api-design
"PR 올리기 전에 체크리스트 돌려줘"       → spring-boot-review
"이 코드 프로덕션에 배포해도 안전해?"    → spring-boot-policy
```

### 레퍼런스 파일

각 스킬에는 상세 레퍼런스가 포함되어 있습니다:

- `spring-boot-scaffold/references/setup-guide.md` — build.gradle, application.yml, Flyway, Docker Compose, JWT 필터 전체 예시
- `spring-boot-scaffold/references/dependency-reference.md` — 의존성 전체 목록과 버전 카탈로그
- `spring-boot-api-design/references/api-design-guide.md` — 예외 계층, DTO 매핑, 페이징, 엔티티 연관관계 함정, OpenAPI 설정
- `spring-boot-review/references/review-checklist.md` — 카테고리별 상세 체크리스트 + grep 패턴
- `spring-boot-policy/references/policy-guide.md` — 정책별 상세 근거와 코드 예시

### 주요 특징

- **레이어드 아키텍처 강제**: Controller → Service → Repository → Entity, DTO만 경계를 넘도록 안내
- **JPA 안전 수칙**: `ddl-auto: validate`, `open-in-view: false`, N+1 방지, 엔티티에 `@Data` 금지 등 자동 점검
- **H2 기반 테스트**: `MODE=PostgreSQL`로 Flyway 마이그레이션까지 검증하는 테스트 설정 기본 제공
- **보안 정책 내장**: 시크릿 관리, Actuator 노출 범위, SQL 인젝션 방지, JWT 처리 규칙 자동 체크

---

## English

### Claude Code Skills for Spring Boot Backend API Development

Four Claude Code skills for developing Spring Boot 4.1 (Java 21) + Gradle backend APIs. Automates layered-architecture discipline, JPA/DB safety rules, and security policy compliance.

### Tech Stack

- Spring Boot 4.1 (Java 21), Gradle
- PostgreSQL + Spring Data JPA, Flyway migrations
- Bean Validation, Spring Boot Actuator (health checks), Lombok
- Spring Security + JWT
- springdoc-openapi (Swagger UI)
- Tests: in-memory H2 (`MODE=PostgreSQL`)

### Skills

| Skill | Purpose |
|-------|---------|
| **spring-boot-scaffold** | Bootstrap a new project — build.gradle, application.yml, package layout, Flyway, Security, Actuator |
| **spring-boot-api-design** | Design REST endpoints — controller/service/repository layering, DTOs, validation, transactions, exception handling, N+1 prevention |
| **spring-boot-review** | Validate against the full pre-merge/pre-deploy checklist — architecture, JPA, security, testing |
| **spring-boot-policy** | Check against architecture/security policy — secrets management, Actuator exposure, SQL injection, CORS, schema-change policy |

### Installation

Copy skill folders to `~/.claude/skills/`:

```bash
git clone <this-repo-url>
cp -r spring-boot-* ~/.claude/skills/
```

Restart Claude Code — skills are auto-detected.

### Usage

Skills trigger automatically through natural conversation:

```
"Bootstrap a new backend project"       → spring-boot-scaffold
"Add an endpoint to fetch orders"        → spring-boot-api-design
"Run the checklist before I open a PR"   → spring-boot-review
"Is this safe to deploy to production?"  → spring-boot-policy
```

### Reference Files

Each skill includes detailed reference docs:

- `spring-boot-scaffold/references/setup-guide.md` — full build.gradle, application.yml, Flyway, Docker Compose, JWT filter examples
- `spring-boot-scaffold/references/dependency-reference.md` — full dependency list and version catalog
- `spring-boot-api-design/references/api-design-guide.md` — exception hierarchy, DTO mapping, pagination, entity relationship pitfalls, OpenAPI config
- `spring-boot-review/references/review-checklist.md` — per-category detailed checklist + grep patterns
- `spring-boot-policy/references/policy-guide.md` — detailed rationale and code examples per policy

### Key Features

- **Enforces layered architecture**: Controller → Service → Repository → Entity, only DTOs cross the boundary
- **JPA safety rules**: `ddl-auto: validate`, `open-in-view: false`, N+1 prevention, no `@Data` on entities — checked automatically
- **H2-based testing baseline**: test config runs real Flyway migrations against H2 in `MODE=PostgreSQL`, not just `ddl-auto: create-drop`
- **Security policy built in**: secrets management, Actuator exposure scope, SQL injection prevention, JWT handling rules checked automatically

---

## License

MIT

## Contributing

PRs welcome!
