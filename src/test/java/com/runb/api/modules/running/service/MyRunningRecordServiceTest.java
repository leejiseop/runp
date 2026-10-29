package com.runb.api.modules.running.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.runb.api.exception.BadRequestException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.running.dto.MyRunningRecordListResponse;
import com.runb.api.modules.running.dto.MyRunningRecordResponse;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
 * 내가 달린 코스 조회(RunningRecordService.getMyRunningRecords) 확인
 * 회원 두 명이 달리고, 한 사람의 끝난 기록만 최신순으로 코스 이름·썸네일과 함께 나오는지 본다. 테스트가 끝나면 롤백
 * 자치구 코드는 실제 서울 코드와 겹치지 않게 99로 시작
 */
// generate_statistics: N+1 이 없는지 실행한 SQL 수를 세려고 켠다 (이 테스트 클래스만)
@SpringBootTest(properties = {"aws.cloudfront.domain=cdn.test", "spring.jpa.properties.hibernate.generate_statistics=true"})
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class MyRunningRecordServiceTest {

    private static final List<CoordinateRequest> PATH = List.of(
            new CoordinateRequest(34.010, 125.035),
            new CoordinateRequest(34.010, 125.050)
    );
    private static final OffsetDateTime STARTED_AT = OffsetDateTime.parse("2026-10-12T07:00:00+09:00");

    @Autowired
    private RunningRecordService runningRecordService;
    @Autowired
    private RunningRecordRepository runningRecordRepository;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private EntityManager entityManager;

    private Member me;
    private Location gu;
    private Long firstId;       // 내가 먼저 달린 기록 (공원 코스, 완주)
    private Long secondId;      // 내가 나중에 달린 기록 (강변 코스, 완주 불인정)
    private Long runningId;     // 내가 달리는 중인 기록 (ended_at 없음)
    private Long discardedId;   // 1km 미만이라 저장하지 않은 기록 (soft delete)
    private Long othersId;      // 다른 사람이 달린 기록
    private Long riverCourseId;

    @BeforeEach
    void setUp() throws ParseException {
        me = saveMember("my-run-me");
        Member other = saveMember("my-run-other");

        MultiPolygon boundary = (MultiPolygon) new WKTReader().read(
                "MULTIPOLYGON(((125.00 34.00, 125.10 34.00, 125.10 34.06, 125.00 34.06, 125.00 34.00)))");
        boundary.setSRID(4326);
        gu = locationRepository.save(Location.builder()
                .name("내기록테스트구")
                .code("99104")
                .boundary(boundary)
                .build());

        Course park = saveCourse(other, "공원 코스");
        Course river = saveCourse(other, "강변 코스");
        riverCourseId = river.getId();

        firstId = saveFinishedRecord(me, park, 0, 3000, 1080, CompletionStatus.COMPLETED);
        othersId = saveFinishedRecord(other, park, 1, 2000, 720, CompletionStatus.COMPLETED);
        discardedId = saveDiscardedRecord(me, park);
        secondId = saveFinishedRecord(me, river, 2, 1386, 600, CompletionStatus.INCOMPLETE);
        runningId = saveRunningRecord(me, river);
    }

    @Test
    void 내가_끝낸_기록만_최신순으로_코스_이름_썸네일과_함께_돌려준다() {
        MyRunningRecordListResponse response = runningRecordService.getMyRunningRecords(me.getId(), null, 10);

        assertThat(response.runningRecords()).extracting(MyRunningRecordResponse::runningRecordId)
                .containsExactly(secondId, firstId)
                .doesNotContain(runningId, discardedId, othersId);
        assertThat(response.totalCount()).isEqualTo(2);
        assertThat(response.hasNext()).isFalse();
        assertThat(response.nextCursor()).isNull();

        MyRunningRecordResponse second = response.runningRecords().getFirst();
        assertThat(second.courseId()).isEqualTo(riverCourseId);
        assertThat(second.courseName()).isEqualTo("강변 코스");
        assertThat(second.courseThumbnail()).isEqualTo("https://cdn.test/course/thumb/강변 코스.png");
        assertThat(second.startedAt()).isAtSameInstantAs(STARTED_AT.plusDays(2));
        assertThat(second.distanceMeters()).isEqualTo(1386);
        assertThat(second.elapsedSeconds()).isEqualTo(600);
        assertThat(second.averagePaceSeconds()).isEqualTo(433);
        assertThat(second.completionStatus()).isEqualTo(CompletionStatus.INCOMPLETE);

        MyRunningRecordResponse first = response.runningRecords().getLast();
        assertThat(first.courseName()).isEqualTo("공원 코스");
        assertThat(first.completionStatus()).isEqualTo(CompletionStatus.COMPLETED);
    }

    @Test
    void 기록과_코스가_많아도_SQL_은_정해진_수만_실행한다_N_플러스_1_없음() {
        // 코스 3개를 두 번씩 더 달려서 내 기록 8개(코스 5곳)로 만든다
        for (int i = 1; i <= 3; i++) {
            Course course = saveCourse(me, "추가 코스 " + i);
            saveFinishedRecord(me, course, 10 + i, 2000, 700, CompletionStatus.COMPLETED);
            saveFinishedRecord(me, course, 20 + i, 2000, 700, CompletionStatus.COMPLETED);
        }
        // 저장 SQL 이 섞이지 않게 DB 로 보내고, 1차 캐시를 비워 실제 조회처럼 만든 뒤 세기 시작
        entityManager.flush();
        entityManager.clear();
        Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        MyRunningRecordListResponse response = runningRecordService.getMyRunningRecords(me.getId(), null, 10);

        assertThat(response.runningRecords()).hasSize(8);
        assertThat(response.runningRecords()).extracting(MyRunningRecordResponse::courseName).doesNotContainNull();
        // 기록 목록 1 + 코스 이름·썸네일 1 + 전체 수 1 (기록·코스 수와 상관없이 3번)
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(3);

        // 다음 페이지는 cursor 기록 조회 1번이 더해진다
        entityManager.clear();
        statistics.clear();
        Long cursor = response.runningRecords().get(3).runningRecordId();
        MyRunningRecordListResponse next = runningRecordService.getMyRunningRecords(me.getId(), cursor, 10);

        assertThat(next.runningRecords()).hasSize(4);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(4);
    }

    @Test
    void 저장한_순서가_아니라_최근에_끝난_순으로_돌려준다() {
        // 가장 나중에 저장했지만 가장 먼저 달린 기록 (예: 예전에 뛴 GPS 기록을 늦게 저장)
        Course river = courseRepository.findById(riverCourseId).orElseThrow();
        Long oldestRunId = saveFinishedRecord(me, river, -5, 2000, 700, CompletionStatus.COMPLETED);

        MyRunningRecordListResponse response = runningRecordService.getMyRunningRecords(me.getId(), null, 10);

        assertThat(response.runningRecords()).extracting(MyRunningRecordResponse::runningRecordId)
                .containsExactly(secondId, firstId, oldestRunId);
    }

    @Test
    void 종료_시각이_같으면_ID_큰_순이고_cursor_로_넘겨도_빠지거나_겹치지_않는다() {
        // 종료 시각이 firstId 와 같은 기록 2개를 더 저장 → firstId 보다 ID 가 커서 firstId 앞에 온다
        Course river = courseRepository.findById(riverCourseId).orElseThrow();
        Long tieA = saveFinishedRecord(me, river, 0, 3000, 1080, CompletionStatus.COMPLETED);
        Long tieB = saveFinishedRecord(me, river, 0, 3000, 1080, CompletionStatus.COMPLETED);

        MyRunningRecordListResponse page1 = runningRecordService.getMyRunningRecords(me.getId(), null, 2);
        MyRunningRecordListResponse page2 = runningRecordService.getMyRunningRecords(me.getId(), page1.nextCursor(), 2);

        assertThat(page1.runningRecords()).extracting(MyRunningRecordResponse::runningRecordId)
                .containsExactly(secondId, tieB);
        assertThat(page2.runningRecords()).extracting(MyRunningRecordResponse::runningRecordId)
                .containsExactly(tieA, firstId);
        assertThat(page2.hasNext()).isFalse();
    }

    @Test
    void 남의_기록이나_없는_기록을_cursor_로_주면_400() {
        assertThatThrownBy(() -> runningRecordService.getMyRunningRecords(me.getId(), othersId, 10))
                .isInstanceOf(BadRequestException.class).hasMessage("INVALID_CURSOR");
        assertThatThrownBy(() -> runningRecordService.getMyRunningRecords(me.getId(), -1L, 10))
                .isInstanceOf(BadRequestException.class).hasMessage("INVALID_CURSOR");
        // 달리는 중인 기록은 목록에 없으므로 cursor 가 될 수 없다
        assertThatThrownBy(() -> runningRecordService.getMyRunningRecords(me.getId(), runningId, 10))
                .isInstanceOf(BadRequestException.class).hasMessage("INVALID_CURSOR");
    }

    @Test
    void cursor_로_다음_페이지를_가져오고_전체_수는_그대로다() {
        MyRunningRecordListResponse first = runningRecordService.getMyRunningRecords(me.getId(), null, 1);
        MyRunningRecordListResponse second = runningRecordService.getMyRunningRecords(me.getId(), first.nextCursor(), 1);

        assertThat(first.runningRecords()).extracting(MyRunningRecordResponse::runningRecordId).containsExactly(secondId);
        assertThat(first.hasNext()).isTrue();
        assertThat(first.nextCursor()).isEqualTo(secondId);
        assertThat(first.totalCount()).isEqualTo(2);

        assertThat(second.runningRecords()).extracting(MyRunningRecordResponse::runningRecordId).containsExactly(firstId);
        assertThat(second.hasNext()).isFalse();
        assertThat(second.totalCount()).isEqualTo(2);
    }

    @Test
    void 달린_기록이_없으면_빈_목록과_0() {
        Long newbieId = saveMember("my-run-newbie").getId();

        MyRunningRecordListResponse response = runningRecordService.getMyRunningRecords(newbieId, null, 10);

        assertThat(response.runningRecords()).isEmpty();
        assertThat(response.totalCount()).isZero();
        assertThat(response.hasNext()).isFalse();
    }

    @Test
    void size_가_범위를_벗어나면_400() {
        assertThatThrownBy(() -> runningRecordService.getMyRunningRecords(me.getId(), null, 0))
                .isInstanceOf(BadRequestException.class).hasMessage("INVALID_PAGE_SIZE");
        assertThatThrownBy(() -> runningRecordService.getMyRunningRecords(me.getId(), null, 21))
                .isInstanceOf(BadRequestException.class).hasMessage("INVALID_PAGE_SIZE");
    }

    private Member saveMember(String loginId) {
        return memberRepository.save(Member.builder()
                .loginId(loginId)
                .password("test")
                .email(loginId + "@test.com")
                .phone("01000000000")
                .build());
    }

    private Course saveCourse(Member member, String name) {
        return courseRepository.save(Course.builder()
                .member(member)
                .location(gu)
                .name(name)
                .thumbnailUrl("https://cdn.test/course/thumb/" + name + ".png")
                .sourceType(SourceType.GPS)
                .courseType(CourseType.ONE_WAY)
                .distanceMeters(1386)
                .path(GeometryUtils.toLineString(PATH))
                .startPoint(GeometryUtils.toPoint(PATH.getFirst()))
                .endPoint(GeometryUtils.toPoint(PATH.getLast()))
                .build());
    }

    // 끝난 기록 (모임 러닝 종료 / GPS 기록 저장). daysAfter: STARTED_AT 에서 며칠 뒤에 달렸는지
    private Long saveFinishedRecord(Member member, Course course, int daysAfter, int distanceMeters,
                                    int elapsedSeconds, CompletionStatus completionStatus) {
        OffsetDateTime startedAt = STARTED_AT.plusDays(daysAfter);
        return runningRecordRepository.save(RunningRecord.builder()
                .member(member)
                .course(course)
                .startedAt(startedAt)
                .endedAt(startedAt.plusSeconds(elapsedSeconds))
                .elapsedSeconds(elapsedSeconds)
                .distanceMeters(distanceMeters)
                .averagePaceSeconds((int) Math.round(elapsedSeconds * 1000.0 / distanceMeters))
                .completionStatus(completionStatus)
                .build()).getId();
    }

    // 모임 러닝을 시작만 한 기록 (ended_at 없음)
    private Long saveRunningRecord(Member member, Course course) {
        return runningRecordRepository.save(RunningRecord.builder()
                .member(member)
                .course(course)
                .startedAt(STARTED_AT.plusDays(3))
                .elapsedSeconds(0)
                .build()).getId();
    }

    // 1km 미만으로 끝내서 저장하지 않은 기록 (끝났지만 soft delete)
    private Long saveDiscardedRecord(Member member, Course course) {
        RunningRecord record = RunningRecord.builder()
                .member(member)
                .course(course)
                .startedAt(STARTED_AT.plusDays(1))
                .endedAt(STARTED_AT.plusDays(1).plusMinutes(3))
                .elapsedSeconds(180)
                .distanceMeters(500)
                .build();
        record.delete();
        return runningRecordRepository.save(record).getId();
    }
}
