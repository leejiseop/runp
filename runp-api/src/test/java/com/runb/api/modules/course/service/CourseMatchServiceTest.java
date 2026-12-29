package com.runb.api.modules.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.runb.api.exception.NotFoundException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseOverlap;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * CourseMatchService(완주 판정, 유사 코스 판정)가 실제 DB(PostGIS)에서 맞게 판정하는지 확인
 *
 * 테스트 코스 3개(직선, 루프, 왕복)를 @BeforeEach에서 직접 만들고, 테스트가 끝나면 롤백
 * 코스들은 서울이 아닌 바다 위 좌표에 서로 2km 이상 떨어뜨려 두어서 실제 데이터나 다른 테스트 코스가 유사 코스 후보로 섞이지 않게 함
 */
@SpringBootTest(properties = "aws.cloudfront.domain=cdn.test")
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class CourseMatchServiceTest {

    // ===== 테스트 코스 경로 (CoordinateRequest는 위도, 경도 순서) =====

    // 직선 코스: 동쪽으로 곧게 약 1,386m
    private static final List<CoordinateRequest> STRAIGHT = List.of(
            new CoordinateRequest(34.010, 125.035),
            new CoordinateRequest(34.010, 125.050)
    );

    // 루프 코스: 정사각형 한 바퀴 약 4,065m (출발점=도착점=왼쪽 아래 모서리)
    private static final List<CoordinateRequest> LOOP = List.of(
            new CoordinateRequest(34.030, 125.035),
            new CoordinateRequest(34.030, 125.045),
            new CoordinateRequest(34.040, 125.045),
            new CoordinateRequest(34.040, 125.035),
            new CoordinateRequest(34.030, 125.035)
    );

    // 왕복 코스: 동쪽으로 갔다가 같은 길로 돌아옴 약 2,770m
    private static final List<CoordinateRequest> ROUND_TRIP = List.of(
            new CoordinateRequest(34.050, 125.035),
            new CoordinateRequest(34.050, 125.050),
            new CoordinateRequest(34.050, 125.035)
    );

    @Autowired
    private CourseMatchService courseMatchService;  // 테스트 대상
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private LocationRepository locationRepository;

    // @BeforeEach에서 만든 코스 ID (각 테스트에서 사용)
    private Long straightId;
    private Long loopId;
    private Long roundTripId;

    @BeforeEach
    void setUp() throws ParseException {
        // 코스 저장에 필요한 회원과 자치구 (판정에는 쓰이지 않지만 코스 테이블이 필수로 요구함)
        Member member = memberRepository.save(Member.builder()
                .loginId("match-test")
                .password("test")
                .email("match-test@test.com")
                .phone("01000000000")
                .build());
        MultiPolygon boundary = (MultiPolygon) new WKTReader().read(
                "MULTIPOLYGON(((125.00 34.00, 125.10 34.00, 125.10 34.06, 125.00 34.06, 125.00 34.00)))");
        boundary.setSRID(4326);
        Location location = locationRepository.save(Location.builder()
                .name("판정테스트구")
                .code("99010")
                .boundary(boundary).build());

        // 테스트 코드 3개 (distanceMeters는 PostGIS로 미리 잰 실제 길이)
        straightId = saveCourse(member, location, CourseType.ONE_WAY, 1386, STRAIGHT);
        loopId = saveCourse(member, location, CourseType.LOOP, 4065, LOOP);
        roundTripId = saveCourse(member, location, CourseType.LOOP, 2770, ROUND_TRIP);
    }

    // ===================== 완주 판정 =====================

    @Test
    void 직선_코스를_그대로_뛰면_완주() {
        assertThat(courseMatchService.isCompleted(straightId, STRAIGHT)).isTrue();
    }

    @Test
    void 직선_코스를_85퍼센트까지_뛰면_완주() {
        // 코스 끝 15% 전에서 멈춤 (커버율 약 87%, 거리 약 85%)
        List<CoordinateRequest> run = List.of(
                new CoordinateRequest(34.010, 125.035),
                new CoordinateRequest(34.010, 125.04775)
        );
        assertThat(courseMatchService.isCompleted(straightId, run)).isTrue();
    }

    @Test
    void 직선_코스를_절반만_뛰면_미완주() {
        // 커버율 약 52% -> 80% 미만
        List<CoordinateRequest> run = List.of(
                new CoordinateRequest(34.010, 125.035),
                new CoordinateRequest(34.010, 125.0425)
        );
        assertThat(courseMatchService.isCompleted(straightId, run)).isFalse();
    }

    @Test
    void 루프를_반대편_모서리에서_출발해_한_바퀴_뛰면_완주() {
        // 오른쪽 위 모서리에서 출발해서 한 바퀴 (출발점이 달라도 같은 길을 다 지나감)
        List<CoordinateRequest> run = List.of(
                new CoordinateRequest(34.040, 125.045),
                new CoordinateRequest(34.040, 125.035),
                new CoordinateRequest(34.030, 125.035),
                new CoordinateRequest(34.030, 125.045),
                new CoordinateRequest(34.040, 125.045)
        );
        assertThat(courseMatchService.isCompleted(loopId, run)).isTrue();
    }

    @Test
    void 왕복_코스를_왕복으로_뛰면_완주() {
        // 같은 길을 두 번 지나는 코스도 구간별 계산 덕분에 100%로 판정
        assertThat(courseMatchService.isCompleted(roundTripId, ROUND_TRIP)).isTrue();
    }

    @Test
    void 왕복_코스를_편도만_뛰면_미완주() {
        // 겹침 비율은 100%지만 뛴 거리가 코스 길이의 50%라서 거리 조건에서 걸러짐
        List<CoordinateRequest> run = List.of(
                new CoordinateRequest(34.050, 125.035),
                new CoordinateRequest(34.050, 125.050)
        );
        assertThat(courseMatchService.isCompleted(roundTripId, run)).isFalse();
    }

    @Test
    void 없는_코스면_404() {
        assertThatThrownBy(() -> courseMatchService.isCompleted(-1L, STRAIGHT))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("COURSE_NOT_FOUND");
    }

    // ===================== 유사 코스 판정 =====================

    @Test
    void 직선_코스와_같은_길이면_직선_코스를_찾는다() {
        // GPS가 약 11m 흔들린 같은 길 (띠 양옆 15m 안)
        List<CoordinateRequest> run = List.of(
                new CoordinateRequest(34.0101, 125.035),
                new CoordinateRequest(34.0101, 125.040),
                new CoordinateRequest(34.0100, 125.045),
                new CoordinateRequest(34.0101, 125.050)
        );
        Optional<CourseOverlap> result = courseMatchService.findSimilarCourse(run);

        assertThat(result).isPresent();                                  // 찾았고
        assertThat(result.get().getCourseId()).isEqualTo(straightId);    // 그게 직선 코스
    }

    @Test
    void 루프를_반대편_모서리에서_출발해도_루프_코스를_찾는다() {
        // 후보를 "코스 출발점"이 아니라 "코스 경로 근처"로 추리기 때문에 찾을 수 있음
        List<CoordinateRequest> run = List.of(
                new CoordinateRequest(34.040, 125.045),
                new CoordinateRequest(34.040, 125.035),
                new CoordinateRequest(34.030, 125.035),
                new CoordinateRequest(34.030, 125.045),
                new CoordinateRequest(34.040, 125.045)
        );
        Optional<CourseOverlap> result = courseMatchService.findSimilarCourse(run);

        assertThat(result).isPresent();
        assertThat(result.get().getCourseId()).isEqualTo(loopId);
    }

    @Test
    void 직선_코스의_절반만_뛴_길은_같은_코스가_아니다() {
        // 코스 중 뛴 비율 약 52% → 80% 미만
        List<CoordinateRequest> run = List.of(
                new CoordinateRequest(34.010, 125.035),
                new CoordinateRequest(34.010, 125.0425)
        );
        assertThat(courseMatchService.findSimilarCourse(run)).isEmpty();
    }

    @Test
    void 직선_코스를_왕복으로_뛴_길은_같은_코스가_아니다() {
        // 겹침 비율은 양쪽 다 100%지만 내 거리가 코스의 2배 → 120% 초과
        List<CoordinateRequest> run = List.of(
                new CoordinateRequest(34.010, 125.035),
                new CoordinateRequest(34.010, 125.050),
                new CoordinateRequest(34.010, 125.035)
        );
        assertThat(courseMatchService.findSimilarCourse(run)).isEmpty();
    }

    @Test
    void 왕복_코스를_편도만_뛴_길은_같은_코스가_아니다() {
        // 겹침 비율은 양쪽 다 100%지만 내 거리가 코스의 절반 → 80% 미만
        List<CoordinateRequest> run = List.of(
                new CoordinateRequest(34.050, 125.035),
                new CoordinateRequest(34.050, 125.050)
        );
        assertThat(courseMatchService.findSimilarCourse(run)).isEmpty();
    }

    @Test
    void 출발점은_코스_근처지만_길이_전혀_안_겹치면_비어_있다() {
        // 직선 코스(위도 34.010)와 나란히 북쪽 약 50m 떨어진 길 (위도 0.00045도 ≈ 50m)
        // - 출발점이 코스 경로 100m 안이라 후보에는 들어감
        // - 양쪽 띠(15m)가 서로 닿지 않아 겹치는 길이가 하나도 없음
        //   -> 예전에는 SUM이 NULL을 돌려줘서 비율 비교에서 NullPointerException(500)이 났음
        List<CoordinateRequest> run = List.of(
                new CoordinateRequest(34.01045, 125.035),
                new CoordinateRequest(34.01045, 125.050)
        );
        assertThat(courseMatchService.findSimilarCourse(run)).isEmpty();
    }

    @Test
    void 근처에_코스가_없으면_비어_있다() {
        // 테스트 코스들과 수 km 떨어진 곳
        List<CoordinateRequest> run = List.of(
                new CoordinateRequest(34.100, 125.200),
                new CoordinateRequest(34.100, 125.215)
        );
        assertThat(courseMatchService.findSimilarCourse(run)).isEmpty();
    }

    // ===================== 도우미 메서드 =====================

    /**
     * 테스트 코스를 저장하고 ID를 돌려줌 (경로의 첫/끝 좌표를 출발/도착점으로)
     */
    private Long saveCourse(Member member, Location location, CourseType type,
                            int distanceM, List<CoordinateRequest> path) {
        Course course = Course.builder()
                .member(member)
                .location(location)
                .name("판정테스트" + type)
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .sourceType(SourceType.GPS)
                .courseType(type)
                .distanceMeters(distanceM)
                .path(GeometryUtils.toLineString(path))
                .startPoint(GeometryUtils.toPoint(path.getFirst()))
                .endPoint(GeometryUtils.toPoint(path.getLast()))
                .build();
        return courseRepository.save(course).getId();
    }
}
