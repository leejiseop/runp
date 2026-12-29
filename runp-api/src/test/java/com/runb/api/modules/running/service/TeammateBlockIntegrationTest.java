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
import com.runb.api.modules.member.dto.MemberBlockListResponse;
import com.runb.api.modules.member.dto.MemberBlockResponse;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.member.service.MemberBlockService;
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
 * 같이 뛴 동료 차단·해제가 실제 DB(유일 제약·soft delete)와 차단 목록 API 에서 맞게 동작하는지
 * 동시 요청은 각자 트랜잭션을 가져야 하므로 테스트에 @Transactional 을 걸지 않고, 만든 데이터는 끝나고 직접 지운다
 */
@SpringBootTest(properties = "aws.cloudfront.domain=cdn.test")
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
class TeammateBlockIntegrationTest {

    private static final String LOCATION_CODE = "99052";
    private static final String BOUNDARY =
            "MULTIPOLYGON(((126.10 35.10, 126.16 35.10, 126.16 35.12, 126.10 35.12, 126.10 35.10)))";
    private static final CoordinateRequest START = new CoordinateRequest(35.110, 126.135);
    private static final CoordinateRequest END = new CoordinateRequest(35.110, 126.145);

    @Autowired
    private RunningTeammateService runningTeammateService;
    @Autowired
    private TeammateKeyCodec teammateKeyCodec;
    @Autowired
    private MemberBlockService memberBlockService;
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
    private Course course;
    private Crew crew;
    private Member me;
    private Member mate;
    private String mateKey;

    @BeforeEach
    void setUp() throws Exception {
        Location location = locationRepository.save(Location.builder()
                .name("차단테스트구").code(LOCATION_CODE)
                .boundary((MultiPolygon) new WKTReader().read(BOUNDARY)).build());
        me = saveMember("block-me");
        mate = saveMember("block-mate");
        course = courseRepository.save(Course.builder()
                .member(me).location(location).name("차단 테스트 코스")
                .sourceType(SourceType.GPS).courseType(CourseType.ONE_WAY).distanceMeters(910)
                .path(GeometryUtils.toLineString(List.of(START, END)))
                .startPoint(GeometryUtils.toPoint(START))
                .endPoint(GeometryUtils.toPoint(END))
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .build());
        crew = crewRepository.save(Crew.builder()
                .course(course).name("차단 테스트 런").startAt(OffsetDateTime.now().minusHours(1))
                .maxParticipants(4)
                .startPoint(course.getStartPoint()).endPoint(course.getEndPoint())
                .build());
        join(me, "달리는 치타", true);
        join(mate, "느긋한 거북", false);
        mateKey = teammateKeyCodec.encode(crew.getId(), mate.getId());
    }

    // 중간에 실패해도 다음 테스트가 깨지지 않도록 이 테스트 전용 자치구 코드 기준으로 모두 지운다
    @AfterEach
    void tearDown() {
        String courseIds = "SELECT co.course_id FROM course co JOIN location l ON l.location_id = co.location_id"
                + " WHERE l.code = '" + LOCATION_CODE + "'";
        memberIds.forEach(id -> jdbcTemplate.update("DELETE FROM member_block WHERE blocker_id = ? OR blocked_id = ?", id, id));
        jdbcTemplate.update("DELETE FROM crew_participant WHERE crew_id IN (SELECT crew_id FROM crew WHERE course_id IN ("
                + courseIds + "))");
        jdbcTemplate.update("DELETE FROM crew WHERE course_id IN (" + courseIds + ")");
        jdbcTemplate.update("DELETE FROM course WHERE course_id IN (" + courseIds + ")");
        jdbcTemplate.update("DELETE FROM location WHERE code = ?", LOCATION_CODE);
        memberIds.forEach(id -> jdbcTemplate.update("DELETE FROM member WHERE member_id = ?", id));
        memberIds.clear();
    }

    @Test
    @DisplayName("차단하면 차단 목록 API 에 이 모임 닉네임·코스로 나오고, 팀원 목록 isBlocked 가 true → 해제하면 false")
    void blockShowsInListAndTeammates() {
        runningTeammateService.block(crew.getId(), me.getId(), mateKey);

        MemberBlockListResponse blocks = memberBlockService.getBlocks(me.getId(), null, 20);
        assertThat(blocks.blocks()).extracting(MemberBlockResponse::nickname, MemberBlockResponse::courseId,
                MemberBlockResponse::courseName).containsExactly(
                org.assertj.core.groups.Tuple.tuple("느긋한 거북", course.getId(), "차단 테스트 코스"));
        assertThat(runningTeammateService.getTeammates(crew.getId(), me.getId()).getFirst().isBlocked()).isTrue();

        runningTeammateService.unblock(crew.getId(), me.getId(), mateKey);

        assertThat(memberBlockService.getBlocks(me.getId(), null, 20).blocks()).isEmpty();
        assertThat(runningTeammateService.getTeammates(crew.getId(), me.getId()).getFirst().isBlocked()).isFalse();
    }

    @Test
    @DisplayName("해제한 뒤 다시 차단하면 지운 행을 되살리지 않고 새 행을 만든다 (유일 제약과 부딪히지 않음)")
    void reblockCreatesNewRow() {
        runningTeammateService.block(crew.getId(), me.getId(), mateKey);
        runningTeammateService.unblock(crew.getId(), me.getId(), mateKey);
        runningTeammateService.block(crew.getId(), me.getId(), mateKey);

        assertThat(countBlocks("deleted_at IS NOT NULL")).isEqualTo(1);
        assertThat(countBlocks("deleted_at IS NULL")).isEqualTo(1);
    }

    @Test
    @DisplayName("같은 동료를 동시에 두 번 차단하면 행은 하나만 생기고, 다른 요청은 409 ALREADY_BLOCKED")
    void concurrentBlock_onlyOneRow() throws Exception {
        Callable<String> block = () -> runningTeammateService.block(crew.getId(), me.getId(), mateKey).blocked() ? "blocked" : "?";

        List<String> results = runConcurrently(block, block);

        assertThat(results).containsExactlyInAnyOrder("blocked", RunningTeammateService.ALREADY_BLOCKED);
        assertThat(countBlocks("deleted_at IS NULL")).isEqualTo(1);
    }

    private Integer countBlocks(String condition) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM member_block WHERE blocker_id = ? AND blocked_id = ? AND crew_id = ? AND " + condition,
                Integer.class, me.getId(), mate.getId(), crew.getId());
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

    private void join(Member member, String nickname, boolean isHost) {
        crewParticipantRepository.save(CrewParticipant.builder()
                .crew(crew).member(member).isHost(isHost).randomNickname(nickname)
                .joinedAt(OffsetDateTime.now().minusHours(2))
                .build());
    }

    private Member saveMember(String loginId) {
        Member member = memberRepository.save(Member.builder()
                .loginId(loginId).password("test").email(loginId + "@test.com").phone("01000000000")
                .build());
        memberIds.add(member.getId());
        return member;
    }
}
