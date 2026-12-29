package com.runb.api.modules.running.service;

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
import com.runb.api.modules.running.dto.RunningStartRequest;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.WKTReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * 같은 회원이 두 탭에서 동시에 러닝을 시작해도 기록은 하나만 생기는지 (회원 행 잠금)
 * 동시 요청은 각자 트랜잭션을 가져야 하므로 테스트에 @Transactional 을 걸지 않고, 만든 데이터는 끝나고 직접 지운다
 */
@SpringBootTest(properties = "aws.cloudfront.domain=cdn.test")
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
class RunningStartConcurrencyTest {

    private static final String LOCATION_CODE = "99051";
    private static final String BOUNDARY =
            "MULTIPOLYGON(((126.00 35.00, 126.06 35.00, 126.06 35.02, 126.00 35.02, 126.00 35.00)))";
    private static final CoordinateRequest START = new CoordinateRequest(35.010, 126.035);
    private static final CoordinateRequest END = new CoordinateRequest(35.010, 126.045);

    @Autowired
    private RunningRecordService runningRecordService;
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
    private JdbcTemplate jdbcTemplate;

    private final List<Long> memberIds = new ArrayList<>();
    private Crew crew;
    private Member runner;

    @BeforeEach
    void setUp() throws Exception {
        Location location = locationRepository.save(Location.builder()
                .name("동시시작테스트구").code(LOCATION_CODE)
                .boundary((MultiPolygon) new WKTReader().read(BOUNDARY)).build());
        Member host = saveMember("run-race-host");
        runner = saveMember("run-race-runner");
        Course course = courseRepository.save(Course.builder()
                .member(host).location(location).name("동시 시작 테스트 코스")
                .sourceType(SourceType.GPS).courseType(CourseType.ONE_WAY).distanceMeters(910)
                .path(GeometryUtils.toLineString(List.of(START, END)))
                .startPoint(GeometryUtils.toPoint(START))
                .endPoint(GeometryUtils.toPoint(END))
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .build());
        // 약속 시간 = 지금 → 바로 시작할 수 있는 모임
        crew = crewRepository.save(Crew.builder()
                .course(course).name("동시 시작 테스트 런").startAt(OffsetDateTime.now())
                .maxParticipants(4)
                .startPoint(course.getStartPoint()).endPoint(course.getEndPoint())
                .build());
        crewParticipantRepository.save(CrewParticipant.builder()
                .crew(crew).member(runner).isHost(true).randomNickname("달리는 치타")
                .joinedAt(OffsetDateTime.now().minusHours(1))
                .build());
    }

    // 중간에 실패해도 다음 테스트가 깨지지 않도록 이 테스트 전용 자치구 코드 기준으로 모두 지운다
    @AfterEach
    void tearDown() {
        String courseIds = "SELECT co.course_id FROM course co JOIN location l ON l.location_id = co.location_id"
                + " WHERE l.code = '" + LOCATION_CODE + "'";
        jdbcTemplate.update("DELETE FROM running_record WHERE course_id IN (" + courseIds + ")");
        jdbcTemplate.update("DELETE FROM crew_participant WHERE crew_id IN (SELECT crew_id FROM crew WHERE course_id IN ("
                + courseIds + "))");
        jdbcTemplate.update("DELETE FROM crew WHERE course_id IN (" + courseIds + ")");
        jdbcTemplate.update("DELETE FROM course WHERE course_id IN (" + courseIds + ")");
        jdbcTemplate.update("DELETE FROM location WHERE code = ?", LOCATION_CODE);
        memberIds.forEach(id -> jdbcTemplate.update("DELETE FROM member WHERE member_id = ?", id));
        memberIds.clear();
    }

    @Test
    @DisplayName("같은 회원이 동시에 두 번 시작하면 기록은 하나만 생기고, 다른 요청은 409 RUNNING_IN_PROGRESS")
    void concurrentStart_onlyOneRecord() throws Exception {
        RunningStartRequest atStart = new RunningStartRequest(START.latitude(), START.longitude(), null, null);
        Callable<String> start = () -> "started-" + runningRecordService.start(crew.getId(), runner.getId(), atStart).runningRecordId();

        List<String> results = runConcurrently(start, start);

        assertThat(results).filteredOn(result -> result.startsWith("started-")).hasSize(1);
        assertThat(results).filteredOn(RunningRecordService.RUNNING_IN_PROGRESS::equals).hasSize(1);
        Integer unfinished = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM running_record WHERE member_id = ? AND ended_at IS NULL AND deleted_at IS NULL",
                Integer.class, runner.getId());
        assertThat(unfinished).isEqualTo(1);
    }

    // 두 작업을 동시에 시작해서 결과(성공 값 또는 실패 메시지)를 순서대로 돌려준다
    @SafeVarargs
    private List<String> runConcurrently(Callable<String>... tasks) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(tasks.length);
        CountDownLatch ready = new CountDownLatch(1);
        try {
            List<Future<String>> futures = new ArrayList<>();
            for (Callable<String> task : tasks) {
                futures.add(executor.submit(() -> {
                    ready.await();
                    try {
                        return task.call();
                    } catch (RuntimeException e) {
                        return e.getMessage();
                    }
                }));
            }
            ready.countDown();
            List<String> results = new ArrayList<>();
            for (Future<String> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private Member saveMember(String loginId) {
        Member member = memberRepository.save(Member.builder()
                .loginId(loginId).password("test").email(loginId + "@test.com").phone("01000000000")
                .build());
        memberIds.add(member.getId());
        return member;
    }
}
