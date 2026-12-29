package com.runb.api.modules.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.modules.course.dto.CourseCreateRequest;
import com.runb.api.modules.course.dto.CourseCreateResponse;
import com.runb.api.modules.course.dto.CourseRecordCreateRequest;
import com.runb.api.modules.course.dto.CourseRecordCreateResponse;
import com.runb.api.modules.course.dto.CourseSimilarRequest;
import com.runb.api.modules.course.dto.CourseSimilarResponse;
import com.runb.api.modules.course.dto.DrawCourseCreateRequest;
import com.runb.api.modules.course.dto.DrawCourseCreateResponse;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.course.repository.CourseTagRepository;
import com.runb.api.modules.image.service.ImageKeyValidator;
import com.runb.api.modules.image.type.ImagePurpose;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.tag.entity.Tag;
import com.runb.api.modules.tag.entity.TagCategory;
import com.runb.api.modules.tag.repository.TagRepository;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import com.runb.api.modules.running.repository.RunningRecordRepository;

/**
 * GpsCourseService(코스 등록, 유사 코스 조회, 기존 코스 완주 기록)가 실제 DB(PostGIS)에서 잘 동작하는지 확인
 *
 * 테스트에 필요한 데이터(회원, 자치구, 태그)는 @BeforeEach에서 직접 만들고,
 * @Transactional 덕분에 테스트가 끝나면 전부 롤백된다.
 * → 내 로컬 DB든, CI의 빈 DB든 어디서 돌려도 같은 결과가 나온다.
 *
 * 테스트 자치구는 서울이 아닌 바다 위(위도 34, 경도 125 근처) 사각형으로 만든다.
 * 진짜 서울 자치구 데이터나 로컬 테스트 데이터와 겹쳐서 결과가 바뀌지 않게 하기 위해서다.
 */
@SpringBootTest(properties = "aws.cloudfront.domain=cdn.test")
// ↑ CDN 주소를 테스트 전용 값으로 고정. CI·로컬 환경변수 값과 상관없이 결과가 같게 한다.
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional // 테스트 하나가 끝날 때마다 DB에 저장한 내용을 롤백
class GpsCourseServiceTest {

    // ===== 테스트용 자치구 경계 (위도 34.00~34.02 사이의 사각형 2개) =====
    // 테스트구B: 경도 125.00~125.03 / 테스트구A: 경도 125.03~125.06 (서로 붙어 있음)
    private static final String BOUNDARY_A =
            "MULTIPOLYGON(((125.03 34.00, 125.06 34.00, 125.06 34.02, 125.03 34.02, 125.03 34.00)))";
    private static final String BOUNDARY_B =
            "MULTIPOLYGON(((125.00 34.00, 125.03 34.00, 125.03 34.02, 125.00 34.02, 125.00 34.00)))";

    // ===== 테스트용 경로 (CoordinateRequest는 위도, 경도 순서) =====

    // 테스트구A 안에서만 움직이는 꺾인 길. 서버 계산 약 1,478m
    private static final List<CoordinateRequest> PATH_IN_A = List.of(
            new CoordinateRequest(34.010, 125.035),
            new CoordinateRequest(34.010, 125.045),
            new CoordinateRequest(34.015, 125.045)
    );

    // 테스트구B에서 출발해 테스트구A로 넘어가는 직선 길. 서버 계산 약 2,309m
    // (B 구간 약 920m < A 구간 약 1,390m → 대표 자치구는 테스트구A)
    private static final List<CoordinateRequest> PATH_B_TO_A = List.of(
            new CoordinateRequest(34.010, 125.020),
            new CoordinateRequest(34.010, 125.045)
    );

    // 두 사각형 밖(위쪽)의 길. 서버 계산 약 1,385m
    private static final List<CoordinateRequest> PATH_OUTSIDE = List.of(
            new CoordinateRequest(34.030, 125.100),
            new CoordinateRequest(34.030, 125.115)
    );

    // 테스트구A 안의 짧은 직선 길. 서버 계산 약 460m (완주 기록 최소 거리 1km 미만)
    private static final List<CoordinateRequest> PATH_SHORT = List.of(
            new CoordinateRequest(34.010, 125.035),
            new CoordinateRequest(34.010, 125.040)
    );

    // 테스트용 러닝 시각: 2026-10-23 06:30 ~ 07:05 (35분), 일시정지 없이 2100초
    private static final OffsetDateTime STARTED_AT = OffsetDateTime.parse("2026-10-23T06:30:00+09:00");
    private static final OffsetDateTime ENDED_AT = OffsetDateTime.parse("2026-10-23T07:05:00+09:00");
    private static final int ELAPSED_SEC = 2100;

    @Autowired
    private GpsCourseService gpsCourseService;  // 테스트 대상
    @Autowired
    private CourseRepository courseRepository;  // 저장 결과 확인용
    @Autowired
    private CourseTagRepository courseTagRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private TagRepository tagRepository;
    @Autowired
    private RunningRecordRepository runningRecordRepository;    // 함께 저장된 기록 확인용
    @MockitoBean
    private ImageKeyValidator imageKeyValidator; // S3 확인은 가짜로 바꿈(테스트에서 진짜 S3을 부르지 않게, 아무 일도 안하면 통과)

    // @BeforeEach에서 만든 테스트 데이터의 ID (각 테스트에서 사용)
    private Long memberId;
    private Long terrainTagId;
    private Long surfaceTagId;
    private Long restroomTagId;

    @BeforeEach
    void setUp() throws ParseException {
        // 1. 코스를 만들 테스트 회원
        Member member = memberRepository.save(Member.builder()
                .loginId("gps-test")
                .password("test")
                .email("gps-test@test.com")
                .phone("01000000000")
                .build());
        memberId = member.getId();

        // 2. 테스트 자치구 2개 (WKTReader: 글자로 적은 도형 → 지도 도형)
        locationRepository.save(Location.builder()
                .name("테스트구A").code("99001").boundary(toMultiPolygon(BOUNDARY_A)).build());
        locationRepository.save(Location.builder()
                .name("테스트구B").code("99002").boundary(toMultiPolygon(BOUNDARY_B)).build());

        // 3. 테스트 태그 3개 (지형, 노면, 화장실)
        terrainTagId = saveTag("평지", TagCategory.TERRAIN);
        surfaceTagId = saveTag("아스팔트", TagCategory.SURFACE);
        restroomTagId = saveTag("있음", TagCategory.RESTROOM);
    }

    @Test
    void 정상_요청이면_코스가_저장되고_태그가_연결된다() {
        // given: 테스트구A 안의 길 + 태그 4개 (지형·노면·화장실 + 기타)
        long courseTagCountBefore = courseTagRepository.count();
        CourseCreateRequest request = new CourseCreateRequest(
                "테스트 코스",
                "테스트 설명",
                "course/photo.jpg",
                CourseType.ONE_WAY,
                1520,                 // 서버 1,478m → 97% → 통과
                PATH_IN_A,
                terrainTagId,
                surfaceTagId,
                restroomTagId,
                "야경 좋음",            // 기타 태그 (없으니 새로 만들어진다)
                "course/thumb/test.png",
                STARTED_AT, ENDED_AT, ELAPSED_SEC
        );

        // when
        CourseCreateResponse response = gpsCourseService.createGpsCourse(memberId, request);

        // then: 응답 값 확인
        assertThat(response.courseId()).isNotNull();
        assertThat(response.memberId()).isEqualTo(memberId);
        assertThat(response.sourceType()).isEqualTo(SourceType.GPS);
        assertThat(response.distanceM()).isEqualTo(1520);                // 프론트 거리를 그대로 저장
        assertThat(response.locationName()).isEqualTo("테스트구A");        // 자치구 자동 판정
        assertThat(response.startPoint().latitude()).isEqualTo(34.010);   // 첫 좌표 = 출발점
        assertThat(response.endPoint().latitude()).isEqualTo(34.015);     // 마지막 좌표 = 도착점
        assertThat(response.photoUrl()).isEqualTo("https://cdn.test/course/photo.jpg"); // 키 → CDN 주소
        assertThat(response.courseThumbnail()).isEqualTo("https://cdn.test/course/thumb/test.png");
        assertThat(response.completionCount()).isEqualTo(1);   // 만든 사람이 첫 완주자

        // then: 첫 러닝 기록이 함께 저장됐는지
        RunningRecord record = runningRecordRepository.findById(response.recordId()).orElseThrow(); // 응답의 기록 ID로 찾기 (없으면 실패)
        assertThat(record.getCourse().getId()).isEqualTo(response.courseId());          // 방금 만든 코스의 기록인지
        assertThat(record.getCompletionStatus()).isEqualTo(CompletionStatus.COMPLETED); // 완주로 저장
        assertThat(record.getDistanceMeters()).isEqualTo(1520);                        // 프론트 거리 그대로
        assertThat(record.getElapsedSeconds()).isEqualTo(ELAPSED_SEC);                 // 운동 시간 그대로
        assertThat(record.getAveragePaceSeconds()).isEqualTo(1382);                    // 2100초 ÷ 1.52km = 1381.6 → 반올림 1382초

        // then: 태그 4개가 코스에 연결됐는지
        assertThat(courseTagRepository.count()).isEqualTo(courseTagCountBefore + 4);
    }

    @Test
    void 그리기_등록은_완주_수_0으로_저장되고_러닝_기록을_만들지_않는다() {
        // given: 테스트구A 안의 길 + 태그 2개 (지형 + 기타)
        long recordCountBefore = runningRecordRepository.count();
        long courseTagCountBefore = courseTagRepository.count();
        DrawCourseCreateRequest request = new DrawCourseCreateRequest(
                "그리기 코스", "그리기 설명", "course/photo.jpg", CourseType.LOOP,
                1520, PATH_IN_A,
                terrainTagId, null, null, "그린 길",
                "course/thumb/draw.png"
        );

        // when
        DrawCourseCreateResponse response = gpsCourseService.createDrawCourse(memberId, request);

        // then: 응답 값 확인
        assertThat(response.courseId()).isNotNull();
        assertThat(response.memberId()).isEqualTo(memberId);
        assertThat(response.sourceType()).isEqualTo(SourceType.DRAW);
        assertThat(response.courseType()).isEqualTo(CourseType.LOOP);
        assertThat(response.distanceM()).isEqualTo(1520);
        assertThat(response.locationName()).isEqualTo("테스트구A");
        assertThat(response.startPoint().latitude()).isEqualTo(34.010);
        assertThat(response.endPoint().latitude()).isEqualTo(34.015);
        assertThat(response.courseThumbnail()).isEqualTo("https://cdn.test/course/thumb/draw.png");
        assertThat(response.completionCount()).isZero();

        // then: DB에도 DRAW로 저장되고, 러닝 기록은 늘지 않고, 태그는 연결됨
        Course saved = courseRepository.findById(response.courseId()).orElseThrow();
        assertThat(saved.getSourceType()).isEqualTo(SourceType.DRAW);
        assertThat(saved.getCompletionCount()).isZero();
        assertThat(runningRecordRepository.count()).isEqualTo(recordCountBefore);
        assertThat(courseTagRepository.count()).isEqualTo(courseTagCountBefore + 2);
    }

    @Test
    void 그리기_등록도_거리가_실제_경로와_다르면_거절된다() {
        // given: 서버 1,478m인데 프론트가 3000m라고 보냄
        DrawCourseCreateRequest request = drawRequest(PATH_IN_A, 3000);

        // when, then
        assertThatThrownBy(() -> gpsCourseService.createDrawCourse(memberId, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("COURSE_DISTANCE_MISMATCH");
    }

    @Test
    void 그리기_등록도_서울_자치구를_지나지_않으면_거절된다() {
        // given: 테스트 자치구 밖의 길
        DrawCourseCreateRequest request = drawRequest(PATH_OUTSIDE, 1400);

        // when, then
        assertThatThrownBy(() -> gpsCourseService.createDrawCourse(memberId, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("COURSE_LOCATION_NOT_FOUND");
    }

    @Test
    void 그리기_등록은_썸네일과_사진_키를_검사한다() {
        // when
        gpsCourseService.createDrawCourse(memberId, new DrawCourseCreateRequest(
                "그리기 코스", null, "course/photo.jpg", CourseType.ONE_WAY,
                1520, PATH_IN_A, null, null, null, null, "course/thumb/draw.png"
        ));

        // then
        verify(imageKeyValidator).validate(ImagePurpose.COURSE_THUMBNAIL, "course/thumb/draw.png");
        verify(imageKeyValidator).validate(ImagePurpose.COURSE, "course/photo.jpg");
    }

    private DrawCourseCreateRequest drawRequest(List<CoordinateRequest> path, int distanceM) {
        return new DrawCourseCreateRequest(
                "그리기 코스", null, null, CourseType.ONE_WAY,
                distanceM, path, null, null, null, null, "course/thumb/draw.png"
        );
    }

    @Test
    void 두_구에_걸치면_더_많이_지나간_구가_대표_자치구가_된다() {
        // given: 테스트구B → 테스트구A 직선 길
        CourseCreateRequest request = basicRequest(PATH_B_TO_A, 2350);

        // when
        CourseCreateResponse response = gpsCourseService.createGpsCourse(memberId, request);

        // then: 대표는 A, 두 번째 칸(location2)에는 B
        assertThat(response.locationName()).isEqualTo("테스트구A");
        Course saved = courseRepository.findById(response.courseId()).orElseThrow();
        assertThat(saved.getLocation2().getName()).isEqualTo("테스트구B");
    }

    @Test
    void 서버_거리가_프론트_거리보다_조금_길어도_1퍼센트_이내면_통과한다() {
        // given: 프론트(하버사인)로 계산하면 2,304m, 서버(PostGIS)는 2,309m (약 100.2%)
        CourseCreateRequest request = basicRequest(PATH_B_TO_A, 2304);

        // when
        CourseCreateResponse response = gpsCourseService.createGpsCourse(memberId, request);

        // then: 거절되지 않고 저장된다 (거리 상한을 101%로 둔 이유)
        assertThat(response.courseId()).isNotNull();
    }

    @Test
    void 거리가_실제_경로와_너무_다르면_거절된다() {
        // given: 실제로는 1,478m인 길을 3,000m라고 보냄 (약 49%)
        CourseCreateRequest request = basicRequest(PATH_IN_A, 3000);

        // when & then
        assertThatThrownBy(() -> gpsCourseService.createGpsCourse(memberId, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("COURSE_DISTANCE_MISMATCH");
    }

    @Test
    void 자치구를_하나도_안_지나가면_거절된다() {
        // given: 테스트 자치구 밖의 길 (거리는 맞게 보냄)
        CourseCreateRequest request = basicRequest(PATH_OUTSIDE, 1400);

        // when & then
        assertThatThrownBy(() -> gpsCourseService.createGpsCourse(memberId, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("COURSE_LOCATION_NOT_FOUND");
    }

    @Test
    void 코스를_등록하면_썸네일과_사진_키를_각각의_용도로_검사한다() {
        // given: 사진까지 있는 정상 요청
        CourseCreateRequest request = new CourseCreateRequest(
                "코스", null, "course/photo.jpg", CourseType.ONE_WAY, 1520, PATH_IN_A,
                null, null, null, null,
                "course/thumb/test.png",
                STARTED_AT, ENDED_AT, ELAPSED_SEC
        );

        // when
        gpsCourseService.createGpsCourse(memberId, request);

        // then: 썸네일은 썸네일 용도로, 사진은 코스 사진 용도로 검사했는지
        verify(imageKeyValidator).validate(ImagePurpose.COURSE_THUMBNAIL, "course/thumb/test.png");
        verify(imageKeyValidator).validate(ImagePurpose.COURSE, "course/photo.jpg");
    }

    @Test
    void 지형_칸에_다른_카테고리_태그를_보내면_거절된다() {
        // given: 지형(terrainTagId) 칸에 노면 태그의 ID를 넣음
        CourseCreateRequest request = new CourseCreateRequest(
                "코스", null, null, CourseType.ONE_WAY, 1520, PATH_IN_A,
                surfaceTagId,  // ← 잘못된 칸
                null, null, null,
                "course/thumb/test.png",
                STARTED_AT, ENDED_AT, ELAPSED_SEC
        );

        // when & then
        assertThatThrownBy(() -> gpsCourseService.createGpsCourse(memberId, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_TAG_CATEGORY");
    }

    @Test
    void 종료_시각이_시작_시각보다_앞이면_거절된다() {
        // given: 종료(06:00)가 시작(06:30)보다 30분 앞
        CourseCreateRequest request = new CourseCreateRequest(
                "코스", null, null, CourseType.ONE_WAY, 1520, PATH_IN_A,
                null, null, null, null,
                "course/thumb/test.png",
                STARTED_AT,
                STARTED_AT.minusMinutes(30),   // ← 시작보다 이른 종료 시각
                ELAPSED_SEC
        );

        // when & then
        assertThatThrownBy(() -> gpsCourseService.createGpsCourse(memberId, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_RUN_TIME");
    }

    // ===== 유사 코스 조회 =====

    @Test
    void 같은_길로_등록된_코스가_있으면_그_코스_정보가_담긴다() {
        // given: 테스트구A 안의 길로 코스를 하나 등록해 둠
        CourseCreateResponse saved = gpsCourseService.createGpsCourse(memberId, basicRequest(PATH_IN_A, 1520));

        // when: 똑같은 길로 같은 코스가 있는지 물어봄
        CourseSimilarResponse response = gpsCourseService.findSimilarCourse(new CourseSimilarRequest(PATH_IN_A));

        // then: 방금 등록한 코스가 정보와 함께 들어옴
        CourseSimilarResponse.SimilarCourse similar = response.similarCourse();
        assertThat(similar).isNotNull();
        assertThat(similar.courseId()).isEqualTo(saved.courseId());
        assertThat(similar.courseName()).isEqualTo("테스트 코스");
        assertThat(similar.locationName()).isEqualTo("테스트구A");   // 엔티티에서 꺼낸 자치구 이름
        assertThat(similar.distanceM()).isEqualTo(1520);             // 등록할 때 저장한 거리
        // 같은 길이라 두 비율 모두 기준(80%) 이상
        assertThat(similar.courseCoverage()).isGreaterThanOrEqualTo(0.8);
        assertThat(similar.runCoverage()).isGreaterThanOrEqualTo(0.8);
    }

    @Test
    void 근처에_코스가_없으면_similarCourse가_null이다() {
        // given: 아무 코스도 등록하지 않음 (바다 위 좌표라 기존 데이터와도 안 겹침)

        // when
        CourseSimilarResponse response = gpsCourseService.findSimilarCourse(new CourseSimilarRequest(PATH_IN_A));

        // then: 에러 없이 "없어요" 응답
        assertThat(response.similarCourse()).isNull();
    }

    @Test
    void 근처_코스와_겹치는_부분이_적으면_similarCourse가_null이다() {
        // given: B→A 직선 코스(경도 125.020~125.045) 등록
        //        PATH_IN_A의 출발점(34.010, 125.035)이 이 코스 위라서 후보로는 뽑힘
        gpsCourseService.createGpsCourse(memberId, basicRequest(PATH_B_TO_A, 2350));

        // when: PATH_IN_A로 물어봄
        //       코스 2,309m 중 겹치는 곳은 경도 125.035~125.045 구간뿐(약 40%) → 기준 80% 미달
        CourseSimilarResponse response = gpsCourseService.findSimilarCourse(new CourseSimilarRequest(PATH_IN_A));

        // then: 후보는 있었지만 같은 코스는 아님
        assertThat(response.similarCourse()).isNull();
    }

    // ===== 기존 코스 완주 기록 =====

    @Test
    void 같은_길로_완주하면_기록이_저장되고_완주_수가_1_오른다() {
        // given: 테스트구A 안의 길로 코스 등록 (만든 사람이 첫 완주자라 완주 수 1)
        CourseCreateResponse saved = gpsCourseService.createGpsCourse(memberId, basicRequest(PATH_IN_A, 1520));

        // when: 같은 길을 뛰고 이 코스의 완주 기록으로 저장
        CourseRecordCreateResponse response =
                gpsCourseService.createCourseRecord(memberId, saved.courseId(), recordRequest(PATH_IN_A));

        // then 1: 응답 값 확인
        assertThat(response.courseId()).isEqualTo(saved.courseId());
        assertThat(response.completionStatus()).isEqualTo(CompletionStatus.COMPLETED);
        assertThat(response.completionCount()).isEqualTo(2);           // 1 → 2
        assertThat(response.distanceM()).isBetween(1450, 1500);        // 서버가 잰 거리(약 1,478m), 프론트 값 아님
        assertThat(response.avgPaceSec())                              // 페이스 = 운동 시간 × 1000 ÷ 거리
                .isEqualTo((int) Math.round(ELAPSED_SEC * 1000.0 / response.distanceM()));

        // then 2: 기록이 실제로 DB에 저장됐는지
        assertThat(runningRecordRepository.findById(response.recordId())).isPresent();

        // then 3: 코스의 완주 수도 DB에서 2로 올라갔는지
        Course course = courseRepository.findById(saved.courseId()).orElseThrow();
        assertThat(course.getCompletionCount()).isEqualTo(2);
    }

    @Test
    void 코스와_다른_길로_뛰었으면_NOT_SAME_COURSE로_거절된다() {
        // given: B→A 직선 코스(약 2,309m) 등록
        CourseCreateResponse saved = gpsCourseService.createGpsCourse(memberId, basicRequest(PATH_B_TO_A, 2350));

        // when & then: PATH_IN_A로 완주했다고 보내도, 코스와 겹치는 곳이 약 40%뿐이라 서버 판정에서 거절
        //              (프론트가 "같은 코스"라고 보내도 서버가 다시 판정한다는 것을 확인)
        assertThatThrownBy(() ->
                gpsCourseService.createCourseRecord(memberId, saved.courseId(), recordRequest(PATH_IN_A)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("NOT_SAME_COURSE");
    }

    @Test
    void 뛴_거리가_1km보다_짧으면_RUN_TOO_SHORT로_거절된다() {
        // given: 코스 하나 등록
        CourseCreateResponse saved = gpsCourseService.createGpsCourse(memberId, basicRequest(PATH_IN_A, 1520));

        // when & then: 약 460m만 뛴 기록은 완주 판정 전에 거절
        assertThatThrownBy(() ->
                gpsCourseService.createCourseRecord(memberId, saved.courseId(), recordRequest(PATH_SHORT)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("RUN_TOO_SHORT");
    }

    @Test
    void 없는_코스에_완주_기록을_보내면_COURSE_NOT_FOUND로_거절된다() {
        // given: 존재하지 않는 코스 ID
        Long notExistCourseId = Long.MAX_VALUE;

        // when & then
        assertThatThrownBy(() ->
                gpsCourseService.createCourseRecord(memberId, notExistCourseId, recordRequest(PATH_IN_A)))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("COURSE_NOT_FOUND");
    }

    @Test
    void 삭제된_코스에_완주_기록을_보내면_COURSE_NOT_FOUND로_거절된다() {
        // given: 코스를 등록한 뒤 삭제(deletedAt에 지금 시각이 들어감 = 소프트 삭제)
        CourseCreateResponse saved = gpsCourseService.createGpsCourse(memberId, basicRequest(PATH_IN_A, 1520));

        courseRepository.findById(saved.courseId()).orElseThrow().delete();

        // when & then: 같은 길로 뛰었어도 삭제된 코스라 기록을 받지 않음
        // (@Transactional 안이라 delete() 한 값이 아래 조회 쿼리 전에 DB로 먼저 보내짐)
        assertThatThrownBy(() -> gpsCourseService.createCourseRecord(memberId, saved.courseId(), recordRequest(PATH_IN_A)))
                .isInstanceOf(NotFoundException.class).hasMessage("COURSE_NOT_FOUND");
    }

    // ===== 테스트를 짧게 쓰기 위한 도우미 메서드 =====

    /** 태그 없이 경로와 거리만 바꿔 가며 쓰는 기본 요청 */
    private CourseCreateRequest basicRequest(List<CoordinateRequest> path, int distanceM) {
        return new CourseCreateRequest(
                "테스트 코스", null, null, CourseType.ONE_WAY, distanceM, path,
                null, null, null, null,
                "course/thumb/test.png",
                STARTED_AT, ENDED_AT, ELAPSED_SEC
        );
    }

    /** 완주 기록 요청: 경로만 바꿔 가며 쓰고, 시각과 운동 시간은 공통 값 */
    private CourseRecordCreateRequest recordRequest(List<CoordinateRequest> path) {
        return new CourseRecordCreateRequest(path, STARTED_AT, ENDED_AT, ELAPSED_SEC);
    }

    /** 태그를 저장하고 ID를 돌려준다 */
    private Long saveTag(String name, TagCategory category) {
        return tagRepository.save(Tag.builder().name(name).category(category).build()).getId();
    }

    /** WKT 글자 → MultiPolygon 도형 (SRID 4326 꼬리표도 붙인다) */
    private MultiPolygon toMultiPolygon(String wkt) throws ParseException {
        MultiPolygon polygon = (MultiPolygon) new WKTReader().read(wkt);
        polygon.setSRID(4326);
        return polygon;
    }
}