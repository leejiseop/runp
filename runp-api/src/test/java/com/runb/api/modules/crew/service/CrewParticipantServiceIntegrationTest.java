package com.runb.api.modules.crew.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.runb.api.exception.ConflictException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.auth.repository.RefreshTokenRepository;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.crew.dto.CrewJoinResponse;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewComment;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.entity.CrewParticipantId;
import com.runb.api.modules.crew.repository.CrewCommentRepository;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.dto.MemberWithdrawRequest;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.member.service.MemberService;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모임 참가·나가기를 실제 DB에서 확인 (잠금·JPQL 쿼리·soft delete)
 * 동시 요청은 각자 트랜잭션을 가져야 하므로 테스트에 @Transactional 을 걸지 않고, 만든 데이터는 끝나고 직접 지운다
 */
@SpringBootTest(properties = {"aws.cloudfront.domain=cdn.test",
        "spring.jpa.properties.hibernate.generate_statistics=true"}) // 이 테스트 클래스만
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
class CrewParticipantServiceIntegrationTest {

    private static final String LOCATION_CODE = "99049";
    private static final String BOUNDARY =
            "MULTIPOLYGON(((125.00 34.00, 125.06 34.00, 125.06 34.02, 125.00 34.02, 125.00 34.00)))";

    @Autowired
    private CrewParticipantService crewParticipantService;
    @Autowired
    private MemberService memberService;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private CrewRepository crewRepository;
    @Autowired
    private CrewParticipantRepository crewParticipantRepository;
    @Autowired
    private CrewCommentRepository crewCommentRepository;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private RunningRecordRepository runningRecordRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @MockitoBean
    private RefreshTokenRepository refreshTokenRepository; // 탈퇴의 로그아웃이 진짜 Redis 를 부르지 않게

    private final List<Long> memberIds = new ArrayList<>();
    private Location location;
    private Course course;
    private Member host;

    @BeforeEach
    void setUp() throws Exception {
        location = locationRepository.save(Location.builder()
                .name("참가테스트구").code(LOCATION_CODE)
                .boundary((MultiPolygon) new WKTReader().read(BOUNDARY)).build());
        host = saveMember("crew-join-host");
        List<CoordinateRequest> path = List.of(new CoordinateRequest(34.010, 125.035), new CoordinateRequest(34.010, 125.045));
        course = courseRepository.save(Course.builder()
                .member(host).location(location).name("참가 테스트 코스")
                .sourceType(SourceType.GPS).courseType(CourseType.ONE_WAY).distanceMeters(920)
                .path(GeometryUtils.toLineString(path))
                .startPoint(GeometryUtils.toPoint(path.getFirst()))
                .endPoint(GeometryUtils.toPoint(path.getLast()))
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .build());
    }

    // 중간에 실패해도 다음 테스트가 중복 키로 깨지지 않도록 이 테스트 전용 자치구 코드 기준으로 모두 지운다
    @AfterEach
    void tearDown() {
        String courseIds = "SELECT co.course_id FROM course co JOIN location l ON l.location_id = co.location_id"
                + " WHERE l.code = '" + LOCATION_CODE + "'";
        String crewIds = "SELECT crew_id FROM crew WHERE course_id IN (" + courseIds + ")";
        jdbcTemplate.update("DELETE FROM running_record WHERE course_id IN (" + courseIds + ")");
        jdbcTemplate.update("DELETE FROM crew_comment WHERE crew_id IN (" + crewIds + ")");
        jdbcTemplate.update("DELETE FROM crew_participant WHERE crew_id IN (" + crewIds + ")");
        jdbcTemplate.update("DELETE FROM crew WHERE course_id IN (" + courseIds + ")");
        jdbcTemplate.update("DELETE FROM course WHERE course_id IN (" + courseIds + ")");
        jdbcTemplate.update("DELETE FROM location WHERE code = ?", LOCATION_CODE);
        memberIds.forEach(id -> jdbcTemplate.update("DELETE FROM member WHERE member_id = ?", id));
        memberIds.clear();
    }

    @Test
    @DisplayName("참가 -> 방장 위임 -> 재참가 -> 마지막 사람이 나가면 모임과 댓글 삭제")
    void joinAndLeaveFlow() {
        Crew crew = saveCrewWithHost(4);
        Member first = saveMember("crew-join-first");
        Member second = saveMember("crew-join-second");

        CrewJoinResponse firstJoin = crewParticipantService.join(crew.getId(), first.getId());
        CrewJoinResponse secondJoin = crewParticipantService.join(crew.getId(), second.getId());
        assertThat(firstJoin.currentParticipants()).isEqualTo(2);
        assertThat(secondJoin.currentParticipants()).isEqualTo(3);
        assertThat(secondJoin.nickname()).isNotEqualTo(firstJoin.nickname());
        assertThatThrownBy(() -> crewParticipantService.join(crew.getId(), first.getId()))
                .isInstanceOf(ConflictException.class).hasMessage("ALREADY_JOINED");

        // 방장이 나가면 가장 먼저 들어온 first 가 방장
        crewParticipantService.leave(crew.getId(), host.getId());
        assertThat(participant(crew, first).getIsHost()).isTrue();
        assertThat(participant(crew, host).getCanceledAt()).isNotNull();

        // 나갔던 방장이 다시 들어오면 일반 참가자로 맨 뒤에 들어가고, 닉네임은 이 모임에서 쓰였던 것과 다르다
        String oldHostNickname = participant(crew, host).getRandomNickname();
        CrewJoinResponse rejoin = crewParticipantService.join(crew.getId(), host.getId());
        assertThat(rejoin.currentParticipants()).isEqualTo(3);
        assertThat(rejoin.nickname()).isNotIn(oldHostNickname, firstJoin.nickname(), secondJoin.nickname());
        assertThat(participant(crew, host).getIsHost()).isFalse();
        assertThat(crewParticipantRepository.findAllByCrewIdInJoinOrder(crew.getId()))
                .extracting(p -> p.getId().getMemberId())
                .containsExactly(first.getId(), second.getId(), host.getId());

        CrewComment comment = crewCommentRepository.save(CrewComment.builder()
                .crew(crew).member(first).content("곧 출발해요").build());

        crewParticipantService.leave(crew.getId(), host.getId());
        crewParticipantService.leave(crew.getId(), second.getId());
        assertThat(crewRepository.findById(crew.getId()).orElseThrow().getDeletedAt()).isNull();
        crewParticipantService.leave(crew.getId(), first.getId());

        assertThat(crewRepository.findById(crew.getId()).orElseThrow().getDeletedAt()).isNotNull();
        assertThat(crewCommentRepository.findById(comment.getId()).orElseThrow().getDeletedAt()).isNotNull();
        assertThatThrownBy(() -> crewParticipantService.join(crew.getId(), second.getId()))
                .isInstanceOf(NotFoundException.class).hasMessage("CREW_NOT_FOUND");
        assertThatThrownBy(() -> crewParticipantService.leave(crew.getId(), first.getId()))
                .isInstanceOf(NotFoundException.class).hasMessage("CREW_NOT_FOUND");
    }

    @Test
    @DisplayName("같은 시간대 다른 모임에 참가 중이면 ALREADY_IN_OTHER_CREW, 그 모임에서 나가면 참가할 수 있다")
    void alreadyInOtherCrew() {
        Crew joined = saveCrewWithHost(4);
        Crew other = saveCrewWithHost(4);
        Member runner = saveMember("crew-join-runner");
        crewParticipantService.join(joined.getId(), runner.getId());

        assertThatThrownBy(() -> crewParticipantService.join(other.getId(), runner.getId()))
                .isInstanceOf(ConflictException.class).hasMessage("ALREADY_IN_OTHER_CREW");

        crewParticipantService.leave(joined.getId(), runner.getId());
        assertThat(crewParticipantService.join(other.getId(), runner.getId()).currentParticipants()).isEqualTo(2);
    }

    @Test
    @DisplayName("모임은 한 번에 하나만: 날짜가 멀어도 다른 모임에 참가 중이면 막고, 완주하면 바로 다음 모임에 참가할 수 있다")
    void joinOneCrewAtATime() {
        Member runner = saveMember("crew-join-one-runner");
        // 날짜가 멀리 떨어진 모임이어도 참가 중이면 다른 모임에 참가할 수 없다 (예전 4시간 간격 규칙과 다름)
        crewParticipantService.join(saveCrewWithHostAt(OffsetDateTime.now().plusDays(1)).getId(), runner.getId());
        Crew farAway = saveCrewWithHostAt(OffsetDateTime.now().plusDays(5));
        assertThatThrownBy(() -> crewParticipantService.join(farAway.getId(), runner.getId()))
                .isInstanceOf(ConflictException.class).hasMessage("ALREADY_IN_OTHER_CREW");

        // 1시간 전에 출발한 모임에 참가 중: 미완주면 막히고, 완주하면 마감(약속 + 4시간) 전이라도 바로 참가할 수 있다
        Member finisher = saveMember("crew-join-one-finisher");
        Crew ran = saveEmptyCrew(OffsetDateTime.now().minusHours(1));
        saveParticipant(ran, finisher, true, OffsetDateTime.now().minusDays(1), null);
        saveRecord(finisher, ran.getStartAt().plusMinutes(1), CompletionStatus.INCOMPLETE);
        assertThatThrownBy(() -> crewParticipantService.join(farAway.getId(), finisher.getId()))
                .isInstanceOf(ConflictException.class).hasMessage("ALREADY_IN_OTHER_CREW");

        saveRecord(finisher, ran.getStartAt().plusMinutes(30), CompletionStatus.COMPLETED); // 다시 뛰어서 완주
        assertThat(crewParticipantService.join(farAway.getId(), finisher.getId()).currentParticipants()).isEqualTo(2);
    }

    @Test
    @DisplayName("완주하지 못했어도 참가 중인 모임의 약속 + 4시간이 지나면 다음 모임에 참가할 수 있다")
    void joinAfterDeadlineWithoutCompletion() {
        Member noShow = saveMember("crew-join-one-noshow");
        Crew missed = saveEmptyCrew(OffsetDateTime.now().minusHours(4).minusMinutes(1));
        saveParticipant(missed, noShow, true, OffsetDateTime.now().minusDays(1), null);

        assertThat(crewParticipantService.join(saveCrewWithHost(4).getId(), noShow.getId()).currentParticipants())
                .isEqualTo(2);
    }

    @Test
    @DisplayName("마지막 한 자리에 두 명이 동시에 참가하면 한 명만 들어가고 다른 한 명은 CREW_FULL")
    void concurrentJoinForLastSeat() throws Exception {
        Crew crew = saveCrewWithHost(2);
        Member a = saveMember("crew-join-race-a");
        Member b = saveMember("crew-join-race-b");

        List<String> results = runConcurrently(
                () -> crewParticipantService.join(crew.getId(), a.getId()).nickname(),
                () -> crewParticipantService.join(crew.getId(), b.getId()).nickname());

        assertThat(results).filteredOn("CREW_FULL"::equals).hasSize(1);
        assertThat(crewParticipantRepository.findAllByCrewIdInJoinOrder(crew.getId()))
                .filteredOn(CrewParticipant::isActive)
                .hasSize(2)
                .extracting(CrewParticipant::getRandomNickname)
                .doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("마지막 남은 사람이 나가는 순간 다른 사람이 참가해도 방장 없는 모임이 남지 않는다")
    void concurrentLeaveAndJoin() throws Exception {
        Crew crew = saveCrewWithHost(4);
        Member joiner = saveMember("crew-join-race-joiner");

        List<String> results = runConcurrently(
                () -> {
                    crewParticipantService.leave(crew.getId(), host.getId());
                    return "LEFT";
                },
                () -> crewParticipantService.join(crew.getId(), joiner.getId()).nickname());

        assertThat(results.getFirst()).isEqualTo("LEFT");
        Crew after = crewRepository.findById(crew.getId()).orElseThrow();
        if ("CREW_NOT_FOUND".equals(results.get(1))) {
            // 삭제가 먼저 끝남 -> 늦게 온 참가는 404
            assertThat(after.getDeletedAt()).isNotNull();
            assertThat(crewParticipantRepository.findById(new CrewParticipantId(crew.getId(), joiner.getId()))).isEmpty();
        } else {
            // 참가가 먼저 끝남 -> 모임은 남고 새로 들어온 사람이 방장
            assertThat(after.getDeletedAt()).isNull();
            assertThat(participant(crew, joiner).getIsHost()).isTrue();
            assertThat(participant(crew, joiner).isActive()).isTrue();
        }
    }

    @Test
    @DisplayName("탈퇴하면 참가 중인 모든 모임에서 나간다 (방장 위임, 혼자 있던 모임은 마감·출발 후여도 댓글과 함께 삭제)")
    void withdrawLeavesAllCrews() {
        // 비밀번호 없는 회원 = 소셜 가입. 비밀번호 확인 없이 탈퇴한다
        Member withdrawer = memberRepository.save(Member.builder()
                .loginId("crew-withdraw-member").email("crew-withdraw-member@test.com").build());
        memberIds.add(withdrawer.getId());
        Member teammate = saveMember("crew-withdraw-teammate");
        OffsetDateTime now = OffsetDateTime.now();

        // 내가 방장인 모임 -> 나 다음으로 들어온 host 에게 위임
        Crew hosted = saveEmptyCrew(now.plusDays(1));
        saveParticipant(hosted, withdrawer, true, now.minusMinutes(30), null);
        saveParticipant(hosted, host, false, now.minusMinutes(20), null);
        saveParticipant(hosted, teammate, false, now.minusMinutes(10), null);
        // 이미 출발했고 다른 사람이 남아 있는 모임 -> 나만 빠지고 모임은 남는다
        Crew startedShared = saveCrewWithHostAt(now.minusHours(1));
        saveParticipant(startedShared, withdrawer, false, now.minusHours(2), null);
        // 혼자 있는 모임 -> 참가 확정 시간이 지났거나(출발 10분 전) 이미 출발했어도 삭제된다
        Crew soloAfterDeadline = saveEmptyCrew(now.plusMinutes(10));
        saveParticipant(soloAfterDeadline, withdrawer, true, now.minusHours(1), null);
        Crew soloStarted = saveEmptyCrew(now.minusHours(1));
        saveParticipant(soloStarted, withdrawer, true, now.minusHours(2), null);
        // 이미 나간 모임 -> 그대로 둔다
        OffsetDateTime leftAt = now.minusDays(1).truncatedTo(ChronoUnit.SECONDS);
        Crew alreadyLeft = saveCrewWithHostAt(now.plusDays(2));
        saveParticipant(alreadyLeft, withdrawer, false, now.minusDays(2), leftAt);

        CrewComment deletedComment = crewCommentRepository.save(CrewComment.builder()
                .crew(soloAfterDeadline).member(withdrawer).content("혼자네요").build());
        CrewComment keptComment = crewCommentRepository.save(CrewComment.builder()
                .crew(hosted).member(withdrawer).content("곧 출발해요").build());

        memberService.withdraw(withdrawer.getId(), new MemberWithdrawRequest(null));

        assertThat(memberRepository.findById(withdrawer.getId()).orElseThrow().getDeletedAt()).isNotNull();

        assertThat(participant(hosted, withdrawer).isActive()).isFalse();
        assertThat(participant(hosted, withdrawer).getIsHost()).isFalse();
        assertThat(participant(hosted, host).getIsHost()).isTrue();
        assertThat(participant(hosted, teammate).getIsHost()).isFalse();
        assertThat(crewRepository.findById(hosted.getId()).orElseThrow().getDeletedAt()).isNull();

        assertThat(participant(startedShared, withdrawer).isActive()).isFalse();
        assertThat(participant(startedShared, host).getIsHost()).isTrue();
        assertThat(crewRepository.findById(startedShared.getId()).orElseThrow().getDeletedAt()).isNull();

        assertThat(participant(soloAfterDeadline, withdrawer).isActive()).isFalse();
        assertThat(crewRepository.findById(soloAfterDeadline.getId()).orElseThrow().getDeletedAt()).isNotNull();
        assertThat(participant(soloStarted, withdrawer).isActive()).isFalse();
        assertThat(crewRepository.findById(soloStarted.getId()).orElseThrow().getDeletedAt()).isNotNull();

        assertThat(participant(alreadyLeft, withdrawer).getCanceledAt()).isEqualTo(leftAt);

        // 삭제된 모임의 댓글만 지워진다
        assertThat(crewCommentRepository.findById(deletedComment.getId()).orElseThrow().getDeletedAt()).isNotNull();
        assertThat(crewCommentRepository.findById(keptComment.getId()).orElseThrow().getDeletedAt()).isNull();
    }

    @Test
    @Transactional
    @DisplayName("탈퇴할 때 참가 중인 모임이 많아도 SQL 은 정해진 수만 실행한다 (N+1 없음)")
    void leaveAllOnWithdrawRunsFixedQueries() {
        Member runner = saveMember("crew-withdraw-many");
        for (int i = 0; i < 5; i++) {
            Crew crew = saveCrewWithHostAt(OffsetDateTime.now().plusDays(1 + i));
            saveParticipant(crew, runner, false, OffsetDateTime.now(), null);
        }
        entityManager.flush();   // 저장 SQL 이 섞이지 않게
        entityManager.clear();   // 1차 캐시를 비워 실제 조회처럼
        Statistics statistics = entityManager.getEntityManagerFactory()
                .unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        crewParticipantService.leaveAllOnWithdraw(runner.getId());

        // 모임 잠금 1 + 참가 기록 1 (참가 취소 UPDATE 는 트랜잭션이 끝날 때 나간다)
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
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

    private CrewParticipant participant(Crew crew, Member member) {
        return crewParticipantRepository.findById(new CrewParticipantId(crew.getId(), member.getId())).orElseThrow();
    }

    private Crew saveCrewWithHost(int maxParticipants) {
        return saveCrewWithHost(OffsetDateTime.now().plusDays(1), maxParticipants);
    }

    private Crew saveCrewWithHostAt(OffsetDateTime startAt) {
        return saveCrewWithHost(startAt, 4);
    }

    private Crew saveEmptyCrew(OffsetDateTime startAt) {
        return crewRepository.save(Crew.builder()
                .course(course).name("참가 테스트 런").startAt(startAt)
                .maxParticipants(4)
                .startPoint(course.getStartPoint()).endPoint(course.getEndPoint())
                .build());
    }

    private void saveParticipant(Crew crew, Member member, boolean isHost, OffsetDateTime joinedAt, OffsetDateTime canceledAt) {
        crewParticipantRepository.save(CrewParticipant.builder()
                .crew(crew).member(member).isHost(isHost).randomNickname("참가자 " + member.getId())
                .joinedAt(joinedAt).canceledAt(canceledAt)
                .build());
    }

    private void saveRecord(Member member, OffsetDateTime startedAt, CompletionStatus status) {
        runningRecordRepository.save(RunningRecord.builder()
                .member(member).course(course)
                .startedAt(startedAt).endedAt(startedAt.plusMinutes(20))
                .elapsedSeconds(1200).distanceMeters(920)
                .completionStatus(status)
                .build());
    }

    private Crew saveCrewWithHost(OffsetDateTime startAt, int maxParticipants) {
        Crew crew = crewRepository.save(Crew.builder()
                .course(course).name("참가 테스트 런").startAt(startAt)
                .maxParticipants(maxParticipants)
                .startPoint(course.getStartPoint()).endPoint(course.getEndPoint())
                .build());
        crewParticipantRepository.save(CrewParticipant.builder()
                .crew(crew).member(host).isHost(true).randomNickname("달리는 치타")
                .joinedAt(OffsetDateTime.now().minusMinutes(10))
                .build());
        return crew;
    }

    private Member saveMember(String loginId) {
        Member member = memberRepository.save(Member.builder()
                .loginId(loginId).password("test").email(loginId + "@test.com").phone("01000000000")
                .build());
        memberIds.add(member.getId());
        return member;
    }
}
