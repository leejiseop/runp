# JPA 조회 방식 규칙: 엔티티 조회 + 배치(IN) 조회 지향

> runp-api 팀 공통 규칙
> 적용: Repository · Service 코드를 새로 쓰거나 고칠 때

## 한 줄 규칙

**Repository 는 엔티티를 돌려주고, 응답 DTO 로 바꾸는 일은 Service 가 한다.**
JPQL `SELECT new ...Response(...)`처럼 Repository 에서 응답 DTO 를 바로 만드는 **DTO 프로젝션은 쓰지 않는다** (아래 "예외"만 허용).
연관 데이터가 필요하면 **ID 를 모아 `IN` 으로 한 번에** 조회하고, Service 에서 이어 붙인다 (애플리케이션 조인).

## 왜

| | DTO 프로젝션 (`SELECT new ...Response`) | 엔티티 조회 + 배치(IN) 조회 (지향) |
|---|---|---|
| Repository 가 아는 것 | 응답 DTO 모양까지 | 엔티티까지만 |
| 응답에 필드 추가 | Repository 의 JPQL 수정 | Service 만 수정 |
| 같은 조회를 다른 화면에서 재사용 | 쿼리를 복사해서 `SELECT new` 만 바꿔야 함 | 그대로 재사용 |
| 쿼리 모양 | 길고 직접 작성 | 메서드 이름 쿼리(derived query)로 짧게 |
| 쿼리 수 | 1번 | 2~3번 (연관 데이터마다 1번, 개수와 무관) |

- Repository 가 응답 DTO 에 묶이면 **결합도가 높아지고 확장성이 낮아진다**. 계층마다 한 가지 역할만 맡기도록(계층 분리 · 단일 책임) 조회는 Repository, 응답 만들기는 Service 로 나눈다.
- 왕복 1~2번 차이보다 **계층 분리와 유지보수**를 우선한다. 성능이 실제 문제로 측정되면 그때 예외로 다룬다.

## 어떻게 (결정 순서)

1. **기본: 엔티티로 조회한다.** 조건이 단순하면 메서드 이름 쿼리를 쓴다.
   ```java
   List<Review> findByMemberIdAndDeletedAtIsNullOrderByIdDesc(Long memberId, Limit limit);
   ```
2. **연관 엔티티의 ID 만 필요하면** 그냥 꺼낸다. 지연 로딩(LAZY) 프록시에서 `getId()` 는 추가 조회를 하지 않는다.
   ```java
   Long courseId = review.getCourse().getId(); // SQL 안 나감
   ```
3. **연관 엔티티의 다른 값(이름 등)이 필요하면** 한 페이지의 ID 를 모아 **IN 으로 한 번만** 조회한다.
   - 연관 엔티티가 가볍고 대부분의 칸이 필요하면: 그 Repository 의 `findAllById(ids)` 또는 `IN` 조회로 엔티티를 가져온다.
   - 연관 엔티티에 **무거운 칸**이 있어 일부 칸만 필요하면: 그 엔티티의 Repository 에 **작은 인터페이스 프로젝션**을 둔다.
     특정 화면의 응답 DTO 가 아니라 "그 엔티티의 일부 칸"이라 어디서든 재사용할 수 있다.
     ```java
     // course/repository/CourseNameView.java
     public interface CourseNameView { Long getId(); String getName(); }

     // CourseRepository — Course.path(좌표 최대 2000개)를 읽지 않으려고 두 칸만
     @Query("SELECT c.id AS id, c.name AS name FROM Course c WHERE c.id IN :ids")
     List<CourseNameView> findNamesByIdIn(@Param("ids") Collection<Long> ids);
     ```
   - ID 목록이 비어 있으면 조회하지 않는다 (`IN ()` 방지).
4. **Service 에서 이어 붙여 응답 DTO 를 만든다.**
   ```java
   Map<Long, String> courseNameById = findCourseNames(page);          // IN 한 번
   Map<Long, List<TagItemResponse>> tags = reviewTagService.findTagsByReviewId(reviewIds); // IN 한 번
   page.stream().map(review -> new MyReviewResponse(
           review.getId(), review.getCourse().getId(),
           courseNameById.get(review.getCourse().getId()), ...)).toList();
   ```

## 절대 하지 말 것: N+1

```java
// ❌ 후기마다 코스를 조회 → 후기 N개면 SQL N+1 번
page.stream().map(review -> review.getCourse().getName()) ...
page.stream().map(review -> courseRepository.findById(review.getCourse().getId())) ...
```

- `getCourse().getName()` 처럼 **ID 가 아닌 값**을 꺼내면 지연 로딩이 일어나 후기마다 SQL 이 나간다.
- `spring.jpa.open-in-view: false` 라서 지연 로딩은 Service 의 트랜잭션 안에서만 가능하다. Controller 에서 꺼내면 오류가 난다.

## 예외: DTO 프로젝션을 써도 되는 경우

아래 경우에는 Repository 에서 일부 칸만 골라 오는 것을 허용한다. **쓰는 이유를 Javadoc 에 적는다.**

| 경우 | 예 |
|---|---|
| 집계·계산을 DB 에서 해야 할 때 (`COUNT`, `SUM`, `GROUP BY`, `EXISTS` 서브쿼리) | 모임 목록의 현재 인원·차단 여부 (`CrewRepository.searchCrews`) |
| 정렬·검색 조건이 연관 엔티티의 칸에 걸려 DB 조인이 꼭 필요할 때 | 자치구 코드로 거르는 코스 목록 |
| 성능 문제를 **측정**으로 확인했을 때 | — |

예외일 때도 **응답 DTO(`dto` 패키지의 `...Response`) 대신 Repository 쪽 조회 결과 타입**에 담는 것을 우선한다.
`CrewSummary`(crew/repository)처럼 원본 값만 담고, 응답 모양으로 바꾸는 일은 `CrewSummaryResponse.from` 같은 곳에서 한다.

## 테스트로 N+1 이 없는지 확인한다

목록 조회를 새로 만들면, 데이터 수가 늘어도 **SQL 수가 그대로인지** 확인하는 테스트를 하나 둔다.

```java
@SpringBootTest(properties = {"aws.cloudfront.domain=cdn.test",
        "spring.jpa.properties.hibernate.generate_statistics=true"}) // 이 테스트 클래스만
@ActiveProfiles("test")
@Transactional
class MyReviewServiceTest {
    @Autowired EntityManager entityManager;

    @Test
    void 후기와_코스가_많아도_SQL_은_정해진_수만_실행한다_N_플러스_1_없음() {
        // ... 후기·코스 여러 개 저장
        entityManager.flush();   // 저장 SQL 이 섞이지 않게
        entityManager.clear();   // 1차 캐시를 비워 실제 조회처럼
        Statistics statistics = entityManager.getEntityManagerFactory()
                .unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        reviewService.getMyReviews(memberId, null, 10);

        // 후기 목록 1 + 코스 이름 1 + 태그 1 + 전체 수 1
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(4);
    }
}
```

## 현재 코드 현황 (2026-10-29 기준)

참고할 예시 코드:
- `ReviewService.getMyReviews` — 후기 엔티티 → `CourseRepository.findNamesByIdIn` → 태그 IN 조회

이 규칙을 정하기 전에 작성된, 응답 DTO 프로젝션(`SELECT new ...Response`)을 쓰는 조회 — 해당 기능을 고칠 일이 생기면 그때 이 규칙에 맞춰 바꾼다 (규칙 적용만을 위해 한꺼번에 고치지는 않는다):

| 위치 | 반환 타입 | 메모 |
|---|---|---|
| `CourseRepository.searchCourses` | `CourseSummaryResponse` | 자치구 코드 검색·정렬 → 예외에 해당할 수 있음 |
| `CourseRepository.findMyCourses` | `CourseSummaryResponse` | 내가 만든 코스. 엔티티 + 자치구 이름 IN 조회로 바꿀 수 있음 |
| `LocationRepository` (자치구 목록) | `LocationResponse` | 자치구 경계(`boundary`)가 무거워 두 칸만 고름 |
| `MemberBlockRepository.findBlocks*` | `MemberBlockResponse` | 차단 목록. 모임·코스·닉네임 IN 조회로 바꿀 수 있음 |

예외로 둔 곳:
- `CrewRepository.searchCrews` → `CrewSummary` (repository 쪽 타입, 인원 수·차단 여부 집계) — 예외 표의 첫 번째 경우

## 체크리스트 (Repository · Service 를 쓰고 나서)

- [ ] Repository 가 `dto` 패키지의 응답 DTO 를 import 하지 않는다 (예외면 이유가 Javadoc 에 있다)
- [ ] 반복문·`stream().map` 안에서 Repository 를 부르거나 연관 엔티티의 ID 가 아닌 값을 꺼내지 않는다
- [ ] 연관 데이터는 ID 를 모아 IN 으로 한 번만 조회하고, 빈 목록이면 조회하지 않는다
- [ ] 무거운 칸(`Course.path`, `Location.boundary` 등)이 있는 엔티티는 필요한 칸만 인터페이스 프로젝션으로 가져온다
- [ ] 목록 조회에는 SQL 수를 확인하는 테스트가 있다
