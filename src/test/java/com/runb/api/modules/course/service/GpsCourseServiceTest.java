package com.runb.api.modules.course.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.runb.api.exception.BadRequestException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.modules.course.dto.CourseCreateRequest;
import com.runb.api.modules.course.dto.CourseCreateResponse;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.course.repository.CourseTagRepository;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.tag.entity.TagCategory;
import com.runb.api.modules.tag.repository.TagRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * GpsCourseService(코스 등록)가 진짜 로컬 DB에서 잘 동작하는지 확인
 *
 * 준비물 (등록된 테스트 데이터):
 * - 회원 1명, 테스트용 자치구 2개(서초구/동작구 사각형), 태그 3개(평지/아스팔트/있음)
 * - Docker DB가 켜져 있어야 하고, Gradle 실행 설정에 환경 변수가 들어있어야 함
 */
@SpringBootTest
@Transactional  // 테스트 하나가 끝날 때마다 DB에 저장한 내용을 롤백, 테스트를 돌려도 코스가 DB에 쌓이지 않게
class GpsCourseServiceTest {
    // 테스트용 경로

    // 서초구 사각형 안에서만 움직이는 꺾인 길, 서버 계산 약 1,439m
    private static final List<CoordinateRequest> PATH_IN_SEOCHO = List.of(
            new CoordinateRequest(37.510, 126.985),
            new CoordinateRequest(37.510, 126.995),
            new CoordinateRequest(37.515, 126.995)
    );

    // 동작구에서 출발해 서초구로 넘어가는 직선 길, 서버 계산 약 2,210m
    // 동작구 구간 약 880m < 서초구 구간 약 1,330m -> 대표 자치구는 서초구
    private static final List<CoordinateRequest> PATH_DONGJAK_TO_SEOCHO = List.of(
            new CoordinateRequest(37.510, 126.970),
            new CoordinateRequest(37.510, 126.995)
    );

    // 테스트 자치구 사각형 밖(위쪽)의 길, 서버 계산 약 1,326m
    private static final List<CoordinateRequest> PATH_OUTSIDE = List.of(
            new CoordinateRequest(37.530, 127.050),
            new CoordinateRequest(37.530, 127.065)
    );

    // @Autowired: 스프링이 이미 만들어 둔 객체를 테스트에 넣어줌
    @Autowired
    private GpsCourseService gpsCourseService;  // 테스트 대상
    @Autowired
    private CourseRepository courseRepository;  // 저장 결과 확인용
    @Autowired
    private CourseTagRepository courseTagRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private TagRepository tagRepository;

    private Long memberId;

    @BeforeEach
        // 각 테스트가 시작되기 직전에 매번 실행됨
    void setUp() {
        // DB에 넣은 테스트 회원의 ID
        memberId = memberRepository.findAll().getFirst().getId();
    }

    @Test
    void 정상_요청이면_코스가_저장되고_태그가_연결된다() {
        // given: 서초구 안의 길 + 태그 4개
        long courseTagCountBefore = courseTagRepository.count();
        CourseCreateRequest request = new CourseCreateRequest(
                "반포 테스트 코스",
                "테스트 설명",
                "course/photo.jpg",
                CourseType.ONE_WAY,
                1480,
                PATH_IN_SEOCHO,
                tagId("평지", TagCategory.TERRAIN),
                tagId("아스팔트", TagCategory.SURFACE),
                tagId("있음", TagCategory.RESTROOM),
                "야경 좋음",
                "course/thumb/test.png"
        );

        // when: 코스 등록
        CourseCreateResponse response = gpsCourseService.createGpsCourse(memberId, request);

        // then: 응답 값 확인
        assertThat(response.courseId()).isNotNull();    // 저장돼서 ID가 생겼는지
        assertThat(response.memberId()).isEqualTo(memberId);
        assertThat(response.courseName()).isEqualTo("반포 테스트 코스");
        assertThat(response.sourceType()).isEqualTo(SourceType.GPS);
        assertThat(response.distanceM()).isEqualTo(1480);   // 프론트 거리를 그대로 저장
        assertThat(response.locationName()).isEqualTo("서초구");   // 자치구 자동 판정
        assertThat(response.startPoint().latitude()).isEqualTo(37.510);  // 첫 좌표 = 출발점
        assertThat(response.endPoint().longitude()).isEqualTo(126.995); // 마지막 좌표 = 도착점
        assertThat(response.photoUrl()).isEqualTo("https://cdn.local.test/course/photo.jpg");    // 키 -> CDN 주소
        assertThat(response.courseThumbnail()).isEqualTo("https://cdn.local.test/course/thumb/test.png");
        assertThat(response.completionCount()).isZero();
        assertThat(courseTagRepository.count()).isEqualTo(courseTagCountBefore + 4);
    }

    @Test
    void 두_구에_걸치면_더_많이_지나간_구가_대표_자치구가_된다() {
        // given: 동작구 -> 서초구 직선 길
        CourseCreateRequest request = basicRequest(PATH_DONGJAK_TO_SEOCHO, 2250);

        // when
        CourseCreateResponse response = gpsCourseService.createGpsCourse(memberId, request);

        // then: 대표는 서초구, 두 번째 칸(location2)에는 동작구
        assertThat(response.locationName()).isEqualTo("서초구");
        Course saved = courseRepository.findById(response.courseId()).orElseThrow();
        assertThat(saved.getLocation2().getName()).isEqualTo("동작구");
    }

    @Test
    void 서버_거리가_프론트_거리보다_조금_길어도_1퍼센트_이내면_통과한다() {
        // given: 프론트(하버사인)로 계산하면 2,205m, 서버(PostGIS)는 2,210m (약 100.2%)
        CourseCreateRequest request = basicRequest(PATH_DONGJAK_TO_SEOCHO, 2205);

        // when
        CourseCreateResponse response = gpsCourseService.createGpsCourse(memberId, request);

        // then: 거절되지 않고 저장된다
        assertThat(response.courseId()).isNotNull();
    }

    @Test
    void 거리가_실제_경로와_너무_다르면_거절된다() {
        // given: 실제로는 1,439m인 길을 3,000m라고 보냄
        CourseCreateRequest request = basicRequest(PATH_IN_SEOCHO, 3000);

        // when & then: 예외 종류와 에러 코드 확인
        assertThatThrownBy(() -> gpsCourseService.createGpsCourse(memberId, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("COURSE_DISTANCE_MISMATCH");
    }

    @Test
    void 서울_자치구를_하나도_안_지나가면_거절된다() {
        // given: 테스트 자치구 사각형 밖의 길(거리는 맞게 보냄)
        CourseCreateRequest request = basicRequest(PATH_OUTSIDE, 1350);

        // when & then
        assertThatThrownBy(() -> gpsCourseService.createGpsCourse(memberId, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("COURSE_LOCATION_NOT_FOUND");
    }

    @Test
    void 썸네일_키가_정해진_폴더가_아니면_거절된다() {
        // given: course/thumb/ 가 아닌 다른 폴더의 키
        CourseCreateRequest request = new CourseCreateRequest(
                "코스", null, null, CourseType.ONE_WAY, 1480, PATH_IN_SEOCHO,
                null, null, null, null,
                "review/abc.png"
        );

        // when & then
        assertThatThrownBy(() -> gpsCourseService.createGpsCourse(memberId, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_THUMBNAIL_KEY");
    }

    @Test
    void 지형_칸에_다른_카테고리_태그를_보내면_거절된다() {
        // given: 지형(terrainTagId)칸에 노면 태그(아스팔트)의 ID를 넣음
        CourseCreateRequest request = new CourseCreateRequest(
                "코스", null, null, CourseType.ONE_WAY, 1480, PATH_IN_SEOCHO,
                tagId("아스팔트", TagCategory.SURFACE),  // ← 잘못된 칸
                null, null, null,
                "course/thumb/test.png"
        );

        // when & then
        assertThatThrownBy(() -> gpsCourseService.createGpsCourse(memberId, request))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_TAG_CATEGORY");
    }

    // 태그 없이 경로와 거리만 바꿔 가며 쓰는 기본 요청
    private CourseCreateRequest basicRequest(List<CoordinateRequest> path, int distanceM) {
        return new CourseCreateRequest(
                "테스트 코스", null, null, CourseType.ONE_WAY, distanceM, path,
                null, null, null, null,
                "course/thumb/test.png"
        );
    }

    // DB에 넣은 테스트 태그 ID를 이름과 카테고리로 찾음
    private Long tagId(String name, TagCategory category) {
        return tagRepository.findByNameAndCategory(name, category).orElseThrow().getId();
    }


}