package com.runb.api.modules.running.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKTReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * V4 의 부분 unique 인덱스(uk_running_record_crew_member)와 미종료 기록 정리 쿼리가 실제 DB에서 맞게 동작하는지 확인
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
    private CrewRepository crewRepository;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private MemberRepository memberRepository;

    private Member member;
    private Course course;
    private Crew crew;

    @BeforeEach
    void setUp() throws ParseException {
        member = memberRepository.save(Member.builder()
                .loginId("running-test").password("test").email("running-test@test.com").phone("01000000000")
                .build());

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

        crew = saveCrew(NOW.minusHours(1));
    }

    @Test
    @DisplayName("1km 미만으로 끝내 soft delete 된 뒤에는 같은 모임에서 다시 기록을 만들 수 있다")
    void restartAfterSoftDelete() {
        RunningRecord first = runningRecordRepository.saveAndFlush(newRecord(crew));
        first.finish(NOW, 300, 800, null, null);
        first.delete();
        runningRecordRepository.flush();

        assertThat(runningRecordRepository.existsByCrew_IdAndMember_IdAndDeletedAtIsNull(crew.getId(), member.getId()))
                .isFalse();

        runningRecordRepository.saveAndFlush(newRecord(crew));

        assertThat(runningRecordRepository.findByCrew_IdAndMember_IdAndDeletedAtIsNull(crew.getId(), member.getId()))
                .isPresent();
    }

    @Test
    @DisplayName("삭제되지 않은 기록이 있으면 같은 모임·회원으로 두 번 저장할 수 없다")
    void duplicateWithoutDelete_violatesUniqueIndex() {
        runningRecordRepository.saveAndFlush(newRecord(crew));

        assertThatThrownBy(() -> runningRecordRepository.saveAndFlush(newRecord(crew)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("정리 쿼리는 기준보다 이른 모임의 미종료 기록만 soft delete 한다")
    void softDeleteUnfinished_onlyTargets() {
        Crew oldCrew = saveCrew(NOW.minusHours(5));
        RunningRecord unfinishedOld = runningRecordRepository.save(newRecord(oldCrew));

        Member other = memberRepository.save(Member.builder()
                .loginId("running-other").password("test").email("running-other@test.com").phone("01000000001")
                .build());
        RunningRecord finishedOld = RunningRecord.builder()
                .crew(oldCrew).member(other).course(course).startedAt(NOW.minusHours(5)).elapsedSeconds(0).build();
        finishedOld.finish(NOW.minusHours(4), 1800, 5000, 360, CompletionStatus.COMPLETED);
        runningRecordRepository.save(finishedOld);

        RunningRecord unfinishedRecent = runningRecordRepository.save(newRecord(crew));

        // 모임 없이 저장되는 GPS 코스 기록 (crew_id NULL) 은 건드리지 않는다
        RunningRecord withoutCrew = runningRecordRepository.save(RunningRecord.builder()
                .member(member).course(course).startedAt(NOW.minusHours(6)).elapsedSeconds(0).build());

        int discarded = runningRecordRepository.softDeleteUnfinishedByCrewStartAtBefore(NOW.minusHours(4).minusMinutes(10), NOW);

        assertThat(discarded).isEqualTo(1);
        assertThat(reload(unfinishedOld).getDeletedAt()).isNotNull();
        assertThat(reload(finishedOld).getDeletedAt()).isNull();
        assertThat(reload(unfinishedRecent).getDeletedAt()).isNull();
        assertThat(reload(withoutCrew).getDeletedAt()).isNull();
    }

    private Crew saveCrew(OffsetDateTime startAt) {
        return crewRepository.save(Crew.builder().course(course).name("러닝 테스트 모임").startAt(startAt).build());
    }

    private RunningRecord newRecord(Crew targetCrew) {
        return RunningRecord.builder()
                .crew(targetCrew).member(member).course(course).startedAt(targetCrew.getStartAt()).elapsedSeconds(0)
                .build();
    }

    private RunningRecord reload(RunningRecord record) {
        return runningRecordRepository.findById(record.getId()).orElseThrow();
    }
}
