package com.runb.api.modules.mannerscore.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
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
import com.runb.api.modules.mannerscore.dto.MannerEvaluation;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationCooldownResponse;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationRequest;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationResponse;
import com.runb.api.modules.mannerscore.entity.MannerscoreVote;
import com.runb.api.modules.mannerscore.repository.MannerscoreVoteRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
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
 * MannerscoreVoteService(매너 평가)가 실제 DB에서 잘 동작하는지 확인
 *
 * 테스트 데이터(회원, 자치구, 코스, 모임, 참가자, 러닝 기록)는 @BeforeEach에서 직접 만들고,
 * @Transactional 덕분에 테스트가 끝나면 전부 롤백된다.
 */
@SpringBootTest
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class MannerscoreVoteServiceTest {

    private static final String BOUNDARY =
            "MULTIPOLYGON(((125.00 34.00, 125.06 34.00, 125.06 34.02, 125.00 34.02, 125.00 34.00)))";

    @Autowired
    private MannerscoreVoteService mannerscoreVoteService;  // 테스트 대상
    @Autowired
    private MannerscoreVoteRepository mannerscoreVoteRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private CourseRepository courseRepository;
    @Autowired
    private CrewRepository crewRepository;
    @Autowired
    private CrewParticipantRepository crewParticipantRepository;
    @Autowired
    private RunningRecordRepository runningRecordRepository;
    @Autowired
    private EntityManager entityManager;

    private Member voter;       // 평가하는 참가자 (러닝 종료)
    private Member target;      // 평가받는 참가자 (러닝 종료)
    private Member outsider;    // 모임 참가자가 아닌 회원
    private Course course;
    private Crew crew;          // 2시간 전에 시작한 모임

    @BeforeEach
    void setUp() throws ParseException {
        voter = saveMember("manner-voter");
        target = saveMember("manner-target");
        outsider = saveMember("manner-outsider");

        Location location = locationRepository.save(Location.builder()
                .name("테스트구").code("99004")
                .boundary((MultiPolygon) new WKTReader().read(BOUNDARY)).build());

        List<CoordinateRequest> path = List.of(
                new CoordinateRequest(34.010, 125.035),
                new CoordinateRequest(34.010, 125.045)
        );
        course = courseRepository.save(Course.builder()
                .member(voter)
                .location(location)
                .name("매너 테스트 코스")
                .sourceType(SourceType.GPS)
                .courseType(CourseType.ONE_WAY)
                .distanceMeters(920)
                .path(GeometryUtils.toLineString(path))
                .startPoint(GeometryUtils.toPoint(path.getFirst()))
                .endPoint(GeometryUtils.toPoint(path.getLast()))
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .build());

        crew = crewRepository.save(Crew.builder()
                .course(course)
                .name("매너 테스트 모임")
                .startAt(OffsetDateTime.now().minusHours(2))
                .maxParticipants(4)
                .startPoint(course.getStartPoint())
                .endPoint(course.getEndPoint())
                .build());

        saveParticipant(voter, true);
        saveParticipant(target, false);
        saveFinishedRunning(voter, crew.getStartAt().plusMinutes(30));
        saveFinishedRunning(target, crew.getStartAt().plusMinutes(40));
    }

    @Test
    void 함께_뛴_참가자를_평가하면_저장되고_14일_뒤_재평가_가능시각을_준다() {
        MannerEvaluationResponse response = evaluate(voter, target, MannerEvaluation.LIKE);

        assertThat(response.crewId()).isEqualTo(crew.getId());
        assertThat(response.targetParticipantId()).isEqualTo(target.getId());

        MannerscoreVote vote = mannerscoreVoteRepository
                .findFirstByVoterIdAndTargetIdAndDeletedAtIsNullOrderByCreatedAtDesc(voter.getId(), target.getId())
                .orElseThrow();
        assertThat(vote.getIsLike()).isTrue();
        // 평가 시점 + 14일을 한국 시간(초 단위)으로 내려준다
        assertThat(response.nextEvaluableAt()).isEqualTo(vote.getCreatedAt().plusDays(14)
                .atZoneSameInstant(ZoneId.of("Asia/Seoul")).toLocalDateTime().truncatedTo(ChronoUnit.SECONDS));
    }

    @Test
    void 평가는_1일에서_2일_사이_랜덤한_반영_시각으로_저장된다() {
        evaluate(voter, target, MannerEvaluation.LIKE);

        MannerscoreVote vote = mannerscoreVoteRepository
                .findFirstByVoterIdAndTargetIdAndDeletedAtIsNullOrderByCreatedAtDesc(voter.getId(), target.getId())
                .orElseThrow();
        // 반영 시각은 저장 직전에 정해서 created_at 보다 아주 조금 앞설 수 있다
        assertThat(vote.getAppliesAt().toInstant()).isBetween(
                vote.getCreatedAt().plusDays(1).minusSeconds(5).toInstant(),
                vote.getCreatedAt().plusDays(2).toInstant());
    }

    @Test
    void 싫어요는_false_로_저장된다() {
        evaluate(voter, target, MannerEvaluation.DISLIKE);

        assertThat(mannerscoreVoteRepository
                .findFirstByVoterIdAndTargetIdAndDeletedAtIsNullOrderByCreatedAtDesc(voter.getId(), target.getId())
                .orElseThrow().getIsLike()).isFalse();
    }

    @Test
    void 본인을_평가하면_400() {
        assertThatThrownBy(() -> evaluate(voter, voter, MannerEvaluation.LIKE))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("SELF_EVALUATION");
    }

    @Test
    void 없는_모임이면_404() {
        MannerEvaluationRequest request = new MannerEvaluationRequest(target.getId(), MannerEvaluation.LIKE);

        assertThatThrownBy(() -> mannerscoreVoteService.evaluate(voter.getId(), -1L, request))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("CREW_NOT_FOUND");
    }

    @Test
    void 모임_참가자가_아니면_403() {
        assertThatThrownBy(() -> evaluate(outsider, target, MannerEvaluation.LIKE))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("NOT_CREW_PARTICIPANT");
    }

    @Test
    void 평가_대상이_모임_참가자가_아니면_404() {
        assertThatThrownBy(() -> evaluate(voter, outsider, MannerEvaluation.LIKE))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("TARGET_PARTICIPANT_NOT_FOUND");
    }

    @Test
    void 대상이_아직_달리는_중이어도_평가할_수_있다() {
        Member runner = saveMember("manner-runner");
        saveParticipant(runner, false);
        runningRecordRepository.save(RunningRecord.builder()
                .member(runner)
                .course(course)
                .startedAt(crew.getStartAt().plusMinutes(5))
                .elapsedSeconds(0)
                .build()); // 종료하지 않은 기록

        MannerEvaluationResponse response = evaluate(voter, runner, MannerEvaluation.LIKE);

        assertThat(response.targetParticipantId()).isEqualTo(runner.getId());
    }

    @Test
    void 대상이_러닝을_하지_않았어도_평가할_수_있다() {
        Member noShow = saveMember("manner-no-show");
        saveParticipant(noShow, false);

        MannerEvaluationResponse response = evaluate(voter, noShow, MannerEvaluation.DISLIKE);

        assertThat(response.targetParticipantId()).isEqualTo(noShow.getId());
    }

    @Test
    void 평가하는_사람이_러닝을_종료하지_않았으면_여전히_403() {
        Member runner = saveMember("manner-voter-running");
        saveParticipant(runner, false);

        assertThatThrownBy(() -> evaluate(runner, target, MannerEvaluation.LIKE))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("RUNNING_NOT_FINISHED");
    }

    @Test
    void 모임_시작_전에_끝난_기록은_이_모임_러닝으로_보지_않는다() {
        Member runner = saveMember("manner-early");
        saveParticipant(runner, false);
        saveFinishedRunning(runner, crew.getStartAt().minusDays(1));

        assertThatThrownBy(() -> evaluate(runner, target, MannerEvaluation.LIKE))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("RUNNING_NOT_FINISHED");
    }

    @Test
    void 같은_상대를_2주_안에_다시_평가하면_409와_재평가_가능시각을_준다() {
        MannerEvaluationResponse first = evaluate(voter, target, MannerEvaluation.LIKE);

        assertThatThrownBy(() -> evaluate(voter, target, MannerEvaluation.DISLIKE))
                .isInstanceOf(ConflictException.class)
                .hasMessage("2주 안에 이미 평가한 상대입니다.")
                .extracting(e -> ((ConflictException) e).getData())
                .isEqualTo(new MannerEvaluationCooldownResponse(first.nextEvaluableAt()));
    }

    @Test
    void 평가하고_2주가_지나면_같은_상대를_다시_평가할_수_있다() {
        evaluate(voter, target, MannerEvaluation.LIKE);
        backdateVotes(15);

        evaluate(voter, target, MannerEvaluation.DISLIKE);

        assertThat(mannerscoreVoteRepository.count()).isEqualTo(2);
    }

    private MannerEvaluationResponse evaluate(Member from, Member to, MannerEvaluation evaluation) {
        return mannerscoreVoteService.evaluate(from.getId(), crew.getId(),
                new MannerEvaluationRequest(to.getId(), evaluation));
    }

    private Member saveMember(String loginId) {
        return memberRepository.save(Member.builder()
                .loginId(loginId)
                .password("test")
                .email(loginId + "@test.com")
                .phone("01000000000")
                .build());
    }

    private void saveParticipant(Member member, boolean isHost) {
        crewParticipantRepository.save(CrewParticipant.builder()
                .crew(crew)
                .member(member)
                .isHost(isHost)
                .randomNickname("달리는 치타")
                .joinedAt(OffsetDateTime.now().minusDays(1))
                .build());
    }

    private void saveFinishedRunning(Member runner, OffsetDateTime endedAt) {
        runningRecordRepository.save(RunningRecord.builder()
                .member(runner)
                .course(course)
                .startedAt(endedAt.minusMinutes(20))
                .endedAt(endedAt)
                .elapsedSeconds(1200)
                .completionStatus(CompletionStatus.COMPLETED)
                .build());
    }

    // created_at 은 auditing 이 채우므로 DB에서 직접 과거로 옮기고, 영속성 컨텍스트를 비워 다시 읽게 한다
    private void backdateVotes(int days) {
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE mannerscore_vote SET created_at = created_at - make_interval(days => :days)")
                .setParameter("days", days)
                .executeUpdate();
        entityManager.clear();
    }
}
