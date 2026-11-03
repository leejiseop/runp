package com.runb.api.modules.running.repository;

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
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * 러닝 기록 조회·정리 쿼리와 모임 일정 native 쿼리가 실제 DB에서 맞게 동작하는지 확인
 */
@SpringBootTest(properties = "aws.cloudfront.domain=cdn.test")
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class RunningRecordRepositoryTest {

    private static final String BOUNDARY =
            "MULTIPOLYGON(((125.00 34.00, 125.06 34.00, 125.06 34.02, 125.00 34.02, 125.00 34.00)))";
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-01T12:00:00+09:00");

    @Autowired
    private RunningRecordRepository runningRecordRepository;
    @Autowired
    private RunningCrewScheduleRepository runningCrewScheduleRepository;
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
    private EntityManager entityManager;

    private Member member;
    private Course course;

    @BeforeEach
    void setUp() throws ParseException {
        member = saveMember("running-test");

        Location location = locationRepository.save(Location.builder()
                .name("테스트구").code("99005")
                .boundary((MultiPolygon) new WKTReader().read(BOUNDARY)).build());

        List<CoordinateRequest> path = List.of(
                new CoordinateRequest(34.010, 125.035),
                new CoordinateRequest(34.010, 125.045)
        );
        course = courseRepository.save(Course.builder()
                .member(member)
                .location(location)
                .name("러닝 테스트 코스")
                .sourceType(SourceType.GPS)
                .courseType(CourseType.ONE_WAY)
                .distanceMeters(920)
                .path(GeometryUtils.toLineString(path))
                .startPoint(GeometryUtils.toPoint(path.getFirst()))
                .endPoint(GeometryUtils.toPoint(path.getLast()))
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .build());
    }

    @Test
    @DisplayName("안 끝난 기록만 진행 중으로 본다 (GPS 기록처럼 ended_at 이 있으면 제외)")
    void unfinishedExists_onlyWithoutEndedAt() {
        runningRecordRepository.save(finishedRecord(member, NOW.minusHours(2)));

        assertThat(runningRecordRepository.existsByMember_IdAndEndedAtIsNullAndDeletedAtIsNull(member.getId()))
                .isFalse();

        runningRecordRepository.save(unfinishedRecord(member, NOW.minusMinutes(10)));

        assertThat(runningRecordRepository.existsByMember_IdAndEndedAtIsNullAndDeletedAtIsNull(member.getId()))
                .isTrue();
    }

    @Test
    @DisplayName("1km 미만으로 끝내 soft delete 된 기록은 진행 중으로 보지 않아 다시 시작할 수 있다")
    void softDeleted_notCountedAsUnfinished() {
        RunningRecord discarded = runningRecordRepository.save(unfinishedRecord(member, NOW.minusMinutes(30)));
        discarded.finish(NOW.minusMinutes(20), 600, 800, null, null);
        discarded.delete();
        runningRecordRepository.flush();

        assertThat(runningRecordRepository.existsByMember_IdAndEndedAtIsNullAndDeletedAtIsNull(member.getId()))
                .isFalse();
        assertThat(runningRecordRepository.findByIdAndDeletedAtIsNull(discarded.getId())).isEmpty();
    }

    @Test
    @DisplayName("정리 쿼리는 기준보다 먼저 시작한 미종료 기록만 soft delete 한다 (GPS 기록은 건드리지 않음)")
    void softDeleteUnfinished_onlyTargets() {
        RunningRecord unfinishedOld = runningRecordRepository.save(unfinishedRecord(member, NOW.minusHours(5)));
        RunningRecord unfinishedRecent = runningRecordRepository.save(unfinishedRecord(member, NOW.minusHours(1)));
        // GPS 코스 기록은 ended_at 이 항상 있다
        RunningRecord gpsRecord = runningRecordRepository.save(finishedRecord(member, NOW.minusHours(6)));

        int discarded = runningRecordRepository.softDeleteUnfinishedStartedBefore(
                NOW.minusHours(4).minusMinutes(15), NOW);

        assertThat(discarded).isEqualTo(1);
        assertThat(reload(unfinishedOld).getDeletedAt()).isNotNull();
        assertThat(reload(unfinishedRecent).getDeletedAt()).isNull();
        assertThat(reload(gpsRecord).getDeletedAt()).isNull();
    }

    @Test
    @DisplayName("모임 일정은 모임이 soft delete 된 뒤에도 조회되고, 도착지는 모임에 저장된 좌표다")
    void schedule_includesDeletedCrew() {
        OffsetDateTime startAt = OffsetDateTime.parse("2026-11-01T07:00:00+09:00");
        // 모임 도착지를 코스 도착점과 다르게 둬서, 코스가 아니라 모임 좌표를 읽는지 확인
        Crew crew = crewRepository.save(Crew.builder().course(course).name("러닝 테스트 모임").startAt(startAt)
                .startPoint(course.getStartPoint())
                .endPoint(GeometryUtils.toPoint(new CoordinateRequest(34.011, 125.046)))
                .build());
        crew.delete();
        crewRepository.flush();
        entityManager.clear();

        CrewSchedule schedule = runningCrewScheduleRepository.findSchedule(crew.getId()).orElseThrow();

        assertThat(schedule.getCourseId()).isEqualTo(course.getId());
        assertThat(schedule.getStartAt()).isEqualTo(startAt.toInstant());
        assertThat(schedule.getEndLatitude()).isEqualTo(34.011);
        assertThat(schedule.getEndLongitude()).isEqualTo(125.046);
        // 준비 정보는 삭제 시각으로 삭제된 모임을 거른다
        assertThat(schedule.getDeletedAt()).isNotNull();
    }

    @Test
    @DisplayName("모임 일정에 모임 출발지 좌표가 들어 있고, 삭제 전이면 삭제 시각은 비어 있다")
    void schedule_includesStartPoint() {
        OffsetDateTime startAt = OffsetDateTime.parse("2026-11-01T07:00:00+09:00");
        // 모임 출발지를 코스 출발점과 다르게 둬서, 코스가 아니라 모임 좌표를 읽는지 확인
        Crew crew = crewRepository.save(Crew.builder().course(course).name("러닝 준비 테스트 모임").startAt(startAt)
                .startPoint(GeometryUtils.toPoint(new CoordinateRequest(33.501, 126.531)))
                .endPoint(course.getEndPoint())
                .build());
        crewRepository.flush();
        entityManager.clear();

        CrewSchedule schedule = runningCrewScheduleRepository.findSchedule(crew.getId()).orElseThrow();

        assertThat(schedule.getStartLatitude()).isEqualTo(33.501);
        assertThat(schedule.getStartLongitude()).isEqualTo(126.531);
        assertThat(schedule.getDeletedAt()).isNull();
    }

    @Test
    @DisplayName("없는 모임이면 일정이 비어 있다")
    void schedule_notFound() {
        assertThat(runningCrewScheduleRepository.findSchedule(-1L)).isEmpty();
    }

    @Test
    @DisplayName("진행 중 기록 조회: 끝난 기록·삭제된 기록은 빼고, 안 끝난 기록 중 가장 최근 것")
    void activeRecord() {
        runningRecordRepository.save(finishedRecord(member, NOW.minusHours(2)));
        RunningRecord abandoned = runningRecordRepository.save(unfinishedRecord(member, NOW.minusMinutes(5)));
        abandoned.delete();
        RunningRecord active = runningRecordRepository.save(unfinishedRecord(member, NOW.minusMinutes(20)));
        runningRecordRepository.flush();

        assertThat(runningRecordRepository
                .findFirstByMember_IdAndEndedAtIsNullAndDeletedAtIsNullOrderByStartedAtDesc(member.getId()))
                .get().extracting(RunningRecord::getId).isEqualTo(active.getId());
        assertThat(runningRecordRepository
                .findFirstByMember_IdAndEndedAtIsNullAndDeletedAtIsNullOrderByStartedAtDesc(saveMember("running-none").getId()))
                .isEmpty();
    }

    @Test
    @DisplayName("기록의 모임 찾기: 참가한(취소 안 한) 같은 코스 모임 중 약속 시간이 범위 안인 것. 삭제된 모임도 찾는다")
    void crewOfRecord() {
        OffsetDateTime startAt = OffsetDateTime.parse("2026-11-01T07:00:00+09:00");
        Crew joined = saveCrew(startAt);
        joinCrew(joined, member, null);
        joined.delete(); // 마감 뒤 삭제된 모임
        Crew canceled = saveCrew(startAt.plusMinutes(1));
        joinCrew(canceled, member, startAt.minusHours(1)); // 참가 취소
        Crew outOfRange = saveCrew(startAt.plusHours(6));
        joinCrew(outOfRange, member, null);
        crewRepository.flush();
        entityManager.clear();

        // 기록을 07:02 에 시작 → 범위: 03:02 ~ 07:07
        OffsetDateTime startedAt = startAt.plusMinutes(2);
        RecordCrew found = runningCrewScheduleRepository.findCrewOfRecord(
                member.getId(), course.getId(), startedAt.minusHours(4), startedAt.plusMinutes(5)).orElseThrow();

        assertThat(found.getCrewId()).isEqualTo(joined.getId());
        assertThat(found.getStartAt()).isEqualTo(startAt.toInstant());
        assertThat(runningCrewScheduleRepository.findCrewOfRecord(
                saveMember("running-stranger").getId(), course.getId(), startedAt.minusHours(4), startedAt.plusMinutes(5)))
                .isEmpty();
    }

    @Test
    @DisplayName("포기(soft delete)한 기록은 정리 배치가 건너뛰고, 정리된 기록은 포기 대상 조회에 잡히지 않는다(→ 404)")
    void abandonAndCleanupDoNotConflict() {
        RunningRecord abandoned = runningRecordRepository.save(unfinishedRecord(member, NOW.minusHours(5)));
        abandoned.delete();
        RunningRecord leftOver = runningRecordRepository.save(unfinishedRecord(member, NOW.minusHours(6)));
        runningRecordRepository.flush();

        int cleaned = runningRecordRepository.softDeleteUnfinishedStartedBefore(NOW.minusHours(4).minusMinutes(15), NOW);

        assertThat(cleaned).isEqualTo(1); // 이미 포기한 기록은 다시 고치지 않는다
        assertThat(runningRecordRepository.findByIdAndDeletedAtIsNull(leftOver.getId())).isEmpty();
        assertThat(runningRecordRepository.findByIdAndDeletedAtIsNull(abandoned.getId())).isEmpty();
    }

    @Test
    @DisplayName("완주 판정 범위: 코스 선에서 15m 안은 띠 안, 밖은 띠 밖. 직선 코스라 구멍 없는 다각형 하나이고 꼭짓점이 적다")
    void courseArea() throws ParseException {
        Crew crew = saveCrew(OffsetDateTime.parse("2026-11-01T07:00:00+09:00"));
        crewRepository.flush();

        String wkt = runningCrewScheduleRepository.findCourseAreaWkt(crew.getId(), 15, 0.00001).orElseThrow();
        Polygon area = (Polygon) new WKTReader().read(wkt);

        // 코스 가운데(34.010, 125.040)에서 북쪽으로 10m · 20m (위도 1도 ≈ 111,320m)
        GeometryFactory factory = new GeometryFactory();
        Point inside = factory.createPoint(new Coordinate(125.040, 34.010 + 10 / 111_320.0));
        Point outside = factory.createPoint(new Coordinate(125.040, 34.010 + 20 / 111_320.0));
        assertThat(area.contains(inside)).isTrue();
        assertThat(area.contains(outside)).isFalse();
        assertThat(area.getNumInteriorRing()).isZero();
        assertThat(area.getExteriorRing().getNumPoints()).isLessThan(20); // quad_segs=2: 양 끝 반원 + 직선 두 줄

        assertThat(runningCrewScheduleRepository.findCourseAreaWkt(-1L, 15, 0.00001)).isEmpty();
    }

    private Crew saveCrew(OffsetDateTime startAt) {
        return crewRepository.save(Crew.builder().course(course).name("진행 중 기록 테스트 모임").startAt(startAt)
                .startPoint(course.getStartPoint()).endPoint(course.getEndPoint())
                .build());
    }

    private void joinCrew(Crew crew, Member runner, OffsetDateTime canceledAt) {
        crewParticipantRepository.save(CrewParticipant.builder()
                .crew(crew).member(runner).isHost(false).randomNickname("닉네임" + crew.getId())
                .joinedAt(crew.getStartAt().minusDays(1)).canceledAt(canceledAt)
                .build());
    }

    private Member saveMember(String loginId) {
        return memberRepository.save(Member.builder()
                .loginId(loginId).password("test").email(loginId + "@test.com").phone("01000000000")
                .build());
    }

    private RunningRecord unfinishedRecord(Member runner, OffsetDateTime startedAt) {
        return RunningRecord.builder()
                .member(runner).course(course).startedAt(startedAt).elapsedSeconds(0)
                .build();
    }

    private RunningRecord finishedRecord(Member runner, OffsetDateTime startedAt) {
        RunningRecord record = unfinishedRecord(runner, startedAt);
        record.finish(startedAt.plusMinutes(30), 1800, 5000, 360, CompletionStatus.COMPLETED);
        return record;
    }

    private RunningRecord reload(RunningRecord record) {
        return runningRecordRepository.findById(record.getId()).orElseThrow();
    }
}
