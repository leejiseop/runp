package com.runb.api.modules.crew.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.WKTReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모임은 한 번에 하나만 참가 규칙: 참가 중인 모임이 끝났는지(완주 또는 약속 + 4시간 경과)를 실제 DB에서 확인
 * 지금 시각은 실제 시계를 쓰므로, 모임 약속 시각을 지금 기준으로 앞뒤로 정해서 저장한다
 */
@SpringBootTest(properties = {"aws.cloudfront.domain=cdn.test",
        "spring.jpa.properties.hibernate.generate_statistics=true"}) // 이 테스트 클래스만
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class OngoingCrewCheckerTest {

    private static final String BOUNDARY =
            "MULTIPOLYGON(((125.00 34.00, 125.06 34.00, 125.06 34.02, 125.00 34.02, 125.00 34.00)))";

    @Autowired
    private OngoingCrewChecker ongoingCrewChecker;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private CrewRepository crewRepository;
    @Autowired
    private CrewParticipantRepository crewParticipantRepository;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private RunningRecordRepository runningRecordRepository;

    // DB 의 timestamptz 는 마이크로초까지라 나노초를 잘라서 경계 비교가 어긋나지 않게 한다
    private final OffsetDateTime now = OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS);
    private Location location;
    private Course course;
    private Course otherCourse;
    private Member runner;

    @BeforeEach
    void setUp() throws Exception {
        location = locationRepository.save(Location.builder()
                .name("한모임테스트구").code("99051")
                .boundary((MultiPolygon) new WKTReader().read(BOUNDARY)).build());
        runner = saveMember("ongoing-runner");
        course = saveCourse("한모임 테스트 코스");
        otherCourse = saveCourse("한모임 다른 코스");
    }

    @Test
    @DisplayName("참가 중인 모임이 없으면 끝나지 않은 모임이 없다")
    void noJoinedCrew() {
        assertThat(ongoingCrewChecker.hasOngoingCrew(runner.getId())).isFalse();
    }

    @Test
    @DisplayName("아직 출발하지 않은 모임에 참가 중이면 끝나지 않은 모임이 있다")
    void joinedCrewNotStarted() {
        join(saveCrew(course, now.plusDays(1)));

        assertThat(ongoingCrewChecker.hasOngoingCrew(runner.getId())).isTrue();
    }

    @Test
    @DisplayName("그 모임을 완주(COMPLETED)하면 약속 + 4시간 전이라도 바로 풀린다")
    void completedCrewReleasesImmediately() {
        Crew crew = saveCrew(course, now.minusHours(1));
        join(crew);
        saveRecord(course, crew.getStartAt().plusMinutes(1), CompletionStatus.COMPLETED, false);

        assertThat(ongoingCrewChecker.hasOngoingCrew(runner.getId())).isFalse();
    }

    @Test
    @DisplayName("완주로 보는 시작 시각 범위는 약속 5분 전 ~ 약속 + 4시간 (양 끝 포함)")
    void completedRecordWindowBoundary() {
        Crew crew = saveCrew(course, now.minusMinutes(30));
        join(crew);
        saveRecord(course, crew.getStartAt().minusMinutes(5), CompletionStatus.COMPLETED, false); // 정확히 5분 전

        assertThat(ongoingCrewChecker.hasOngoingCrew(runner.getId())).isFalse();
    }

    @Test
    @DisplayName("미완주(INCOMPLETE)면 약속 + 4시간 전까지는 풀리지 않는다")
    void incompleteCrewBeforeDeadline() {
        Crew crew = saveCrew(course, now.minusHours(1));
        join(crew);
        saveRecord(course, crew.getStartAt().plusMinutes(1), CompletionStatus.INCOMPLETE, false);

        assertThat(ongoingCrewChecker.hasOngoingCrew(runner.getId())).isTrue();
    }

    @Test
    @DisplayName("미완주·노쇼라도 약속 + 4시간이 지나면 풀린다")
    void incompleteOrNoShowAfterDeadline() {
        Crew incomplete = saveCrew(course, now.minusHours(4).minusMinutes(1));
        join(incomplete);
        saveRecord(course, incomplete.getStartAt().plusMinutes(1), CompletionStatus.INCOMPLETE, false);
        join(saveCrew(otherCourse, now.minusHours(5))); // 노쇼 (기록 없음)

        assertThat(ongoingCrewChecker.hasOngoingCrew(runner.getId())).isFalse();
    }

    @Test
    @DisplayName("노쇼·포기(삭제된 기록)는 약속 + 4시간 전까지는 풀리지 않는다")
    void noShowOrAbandonedBeforeDeadline() {
        Crew crew = saveCrew(course, now.minusHours(3));
        join(crew);
        saveRecord(course, crew.getStartAt().plusMinutes(1), CompletionStatus.COMPLETED, true); // 삭제된 기록은 세지 않는다

        assertThat(ongoingCrewChecker.hasOngoingCrew(runner.getId())).isTrue();
    }

    @Test
    @DisplayName("다른 코스이거나 시간 범위 밖인 완주 기록은 그 모임의 완주로 보지 않는다")
    void completedRecordOfOtherCourseOrTime() {
        Crew crew = saveCrew(course, now.minusHours(1));
        join(crew);
        saveRecord(otherCourse, crew.getStartAt().plusMinutes(1), CompletionStatus.COMPLETED, false); // 다른 코스
        saveRecord(course, crew.getStartAt().minusMinutes(6), CompletionStatus.COMPLETED, false);     // 5분 전보다 이름

        assertThat(ongoingCrewChecker.hasOngoingCrew(runner.getId())).isTrue();
    }

    @Test
    @DisplayName("참가 취소한 모임과 삭제된 모임은 세지 않는다")
    void canceledOrDeletedCrewIsIgnored() {
        Crew canceled = saveCrew(course, now.plusDays(1));
        saveParticipant(canceled, now.minusMinutes(10));
        Crew deleted = saveCrew(otherCourse, now.plusDays(1));
        join(deleted);
        deleted.delete();

        assertThat(ongoingCrewChecker.hasOngoingCrew(runner.getId())).isFalse();
    }

    @Test
    @DisplayName("참가 중인 모임이 여러 개면 하나라도 끝나지 않았으면 끝나지 않은 모임이 있다")
    void anyOngoingAmongMany() {
        Crew completed = saveCrew(course, now.minusHours(2));
        join(completed);
        saveRecord(course, completed.getStartAt().plusMinutes(1), CompletionStatus.COMPLETED, false);
        join(saveCrew(otherCourse, now.plusDays(1))); // 규칙 전에 참가해 둔 다른 모임

        assertThat(ongoingCrewChecker.hasOngoingCrew(runner.getId())).isTrue();
    }

    @Test
    @DisplayName("참가 중인 모임이 많아도 SQL 은 참가 모임 1번 + 완주 기록 1번만 실행한다 (N+1 없음)")
    void fixedQueryCount() {
        for (int i = 0; i < 3; i++) {
            Crew crew = saveCrew(i % 2 == 0 ? course : otherCourse, now.minusHours(3).plusMinutes(i * 10L));
            join(crew);
            saveRecord(crew.getCourse(), crew.getStartAt().plusMinutes(1), CompletionStatus.COMPLETED, false);
        }
        entityManager.flush();   // 저장 SQL 이 섞이지 않게
        entityManager.clear();   // 1차 캐시를 비워 실제 조회처럼
        Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        assertThat(ongoingCrewChecker.hasOngoingCrew(runner.getId())).isFalse();
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
    }

    private void join(Crew crew) {
        saveParticipant(crew, null);
    }

    private void saveParticipant(Crew crew, OffsetDateTime canceledAt) {
        crewParticipantRepository.save(CrewParticipant.builder()
                .crew(crew).member(runner).isHost(true).randomNickname("달리는 치타")
                .joinedAt(now.minusDays(1)).canceledAt(canceledAt)
                .build());
    }

    private Crew saveCrew(Course crewCourse, OffsetDateTime startAt) {
        return crewRepository.save(Crew.builder()
                .course(crewCourse).name("한모임 테스트 런").startAt(startAt)
                .maxParticipants(4)
                .startPoint(crewCourse.getStartPoint()).endPoint(crewCourse.getEndPoint())
                .build());
    }

    private void saveRecord(Course recordCourse, OffsetDateTime startedAt, CompletionStatus status, boolean deleted) {
        RunningRecord record = runningRecordRepository.save(RunningRecord.builder()
                .member(runner).course(recordCourse)
                .startedAt(startedAt).endedAt(startedAt.plusMinutes(20))
                .elapsedSeconds(1200).distanceMeters(920)
                .completionStatus(status)
                .build());
        if (deleted) {
            record.delete();
        }
    }

    private Course saveCourse(String name) {
        List<CoordinateRequest> path = List.of(new CoordinateRequest(34.010, 125.035), new CoordinateRequest(34.010, 125.045));
        return courseRepository.save(Course.builder()
                .member(runner).location(location).name(name)
                .sourceType(SourceType.GPS).courseType(CourseType.ONE_WAY).distanceMeters(920)
                .path(GeometryUtils.toLineString(path))
                .startPoint(GeometryUtils.toPoint(path.getFirst()))
                .endPoint(GeometryUtils.toPoint(path.getLast()))
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .build());
    }

    private Member saveMember(String loginId) {
        return memberRepository.save(Member.builder()
                .loginId(loginId).password("test").email(loginId + "@test.com").phone("01000000000")
                .build());
    }
}
