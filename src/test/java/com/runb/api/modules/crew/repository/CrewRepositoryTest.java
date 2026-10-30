package com.runb.api.modules.crew.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.course.entity.SourceType;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.crew.dto.CrewSort;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.location.repository.LocationRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.entity.MemberBlock;
import com.runb.api.modules.member.repository.MemberBlockRepository;
import com.runb.api.modules.member.repository.MemberRepository;
import jakarta.persistence.EntityManager;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모임 목록 조회 쿼리(searchCrews)가 실제 DB에서 조건·인원·차단 여부를 맞게 계산하는지 확인
 * 다른 테스트 데이터와 섞이지 않도록 모든 조회에 이 테스트 전용 자치구 코드를 건다
 */
@SpringBootTest(properties = "aws.cloudfront.domain=cdn.test")
@ActiveProfiles("test") // 일회용 PostGIS 컨테이너 사용 (src/test/resources/application-test.yml)
@Transactional
class CrewRepositoryTest {

    private static final String LOCATION_CODE = "99034";
    private static final String BOUNDARY =
            "MULTIPOLYGON(((125.00 34.00, 125.06 34.00, 125.06 34.02, 125.00 34.02, 125.00 34.00)))";
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2099-10-24T12:00:00+09:00");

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
    private MemberBlockRepository memberBlockRepository;
    @Autowired
    private EntityManager entityManager;

    private Member me;
    private Member other;
    private Course yeouido;
    private Course seokchon;

    @BeforeEach
    void setUp() throws ParseException {
        me = saveMember("crew-list-me");
        other = saveMember("crew-list-other");

        Location location = locationRepository.save(Location.builder()
                .name("테스트구").code(LOCATION_CODE)
                .boundary((MultiPolygon) new WKTReader().read(BOUNDARY)).build());

        yeouido = saveCourse(location, "여의도 한강공원 코스");
        seokchon = saveCourse(location, "석촌호수 한 바퀴");
    }

    @Test
    @DisplayName("출발 전·삭제 안 된 모임만, 참가 취소를 뺀 인원으로 가져온다")
    void search_countsActiveParticipants() {
        Crew recruiting = saveCrew(yeouido, "아침 런", NOW.plusHours(1), 4);
        join(recruiting, me, null);
        join(recruiting, other, NOW.minusHours(1)); // 참가 취소한 사람은 인원에서 뺀다

        Crew past = saveCrew(yeouido, "이미 출발한 런", NOW.minusMinutes(5), 4);
        join(past, me, null);
        Crew deleted = saveCrew(yeouido, "삭제된 런", NOW.plusHours(2), 4);
        deleted.delete();

        List<CrewSummary> crews = search(null, "", null, true).getContent();

        assertThat(crews).extracting(CrewSummary::crewId).containsExactly(recruiting.getId());
        CrewSummary crew = crews.getFirst();
        assertThat(crew.courseId()).isEqualTo(yeouido.getId());
        assertThat(crew.courseName()).isEqualTo("여의도 한강공원 코스");
        assertThat(crew.locationName()).isEqualTo("테스트구");
        assertThat(crew.courseThumbnailUrl()).isEqualTo("https://cdn.test/course/thumb/test.png");
        assertThat(crew.currentParticipants()).isEqualTo(1L);
        assertThat(crew.hasBlockedParticipant()).isFalse();
    }

    @Test
    @DisplayName("includeFull=false 면 정원이 찬 모임을 뺀다")
    void search_excludeFull() {
        Crew full = saveCrew(yeouido, "꽉 찬 런", NOW.plusHours(1), 2);
        join(full, me, null);
        join(full, other, null);
        Crew open = saveCrew(yeouido, "여유 런", NOW.plusHours(2), 2);
        join(open, me, null);

        assertThat(search(null, "", null, true).getContent())
                .extracting(CrewSummary::crewId).containsExactly(full.getId(), open.getId());
        Page<CrewSummary> withoutFull = search(null, "", null, false);
        assertThat(withoutFull.getContent()).extracting(CrewSummary::crewId).containsExactly(open.getId());
        assertThat(withoutFull.getTotalElements()).isEqualTo(1);
    }

    @Test
    @DisplayName("모임 이름은 코스 이름으로 나오고, 검색어는 코스명에 부분 일치, courseId 는 그 코스만")
    void search_keywordAndCourse() {
        // 예전처럼 crew.name 에 다른 이름이 저장돼 있어도 모임 이름은 코스 이름으로 나온다
        Crew sweetPotato = saveCrew(yeouido, "고구마 런", NOW.plusHours(1), 4);
        Crew lake = saveCrew(seokchon, "퇴근 후 가볍게", NOW.plusHours(2), 4);

        List<CrewSummary> yeouidoCrews = search(null, "여의도", null, true).getContent();
        assertThat(yeouidoCrews).extracting(CrewSummary::crewId).containsExactly(sweetPotato.getId());
        assertThat(yeouidoCrews.getFirst().crewName()).isEqualTo("여의도 한강공원 코스");
        // crew.name 으로는 더 이상 검색하지 않는다
        assertThat(search(null, "고구마", null, true).getContent()).isEmpty();
        assertThat(search(null, "석촌호수", null, true).getContent())
                .extracting(CrewSummary::crewId).containsExactly(lake.getId());
        assertThat(search(seokchon.getId(), "", null, true).getContent())
                .extracting(CrewSummary::crewId).containsExactly(lake.getId());
    }

    @Test
    @DisplayName("startTo 가 있으면 그 시각 전에 출발하는 모임만")
    void search_startTo() {
        Crew today = saveCrew(yeouido, "오늘 런", NOW.plusHours(1), 4);
        saveCrew(yeouido, "내일 런", NOW.plusDays(1), 4);

        assertThat(search(null, "", NOW.plusHours(12), true).getContent())
                .extracting(CrewSummary::crewId).containsExactly(today.getId());
    }

    @Test
    @DisplayName("내가 차단한(해제 안 한) 사람이 참가 중이면 hasBlockedParticipant=true")
    void search_hasBlockedParticipant() {
        Member blocked = saveMember("crew-list-blocked");
        Member unblocked = saveMember("crew-list-unblocked");
        Crew withBlocked = saveCrew(yeouido, "차단한 사람 있는 런", NOW.plusHours(1), 4);
        join(withBlocked, blocked, null);
        Crew withUnblocked = saveCrew(yeouido, "차단 해제한 사람 있는 런", NOW.plusHours(2), 4);
        join(withUnblocked, unblocked, null);

        memberBlockRepository.save(MemberBlock.builder().blocker(me).blocked(blocked).build());
        MemberBlock released = memberBlockRepository.save(MemberBlock.builder().blocker(me).blocked(unblocked).build());
        released.delete();

        List<CrewSummary> crews = search(null, "", null, true).getContent();

        assertThat(crews).extracting(CrewSummary::hasBlockedParticipant).containsExactly(true, false);
    }

    @Test
    @DisplayName("비로그인(memberId=null)이면 오류 없이 조회되고 hasBlockedParticipant=false")
    void search_withoutLogin() {
        Member blocked = saveMember("crew-list-blocked-guest");
        Crew crew = saveCrew(yeouido, "비로그인 조회 런", NOW.plusHours(1), 4);
        join(crew, blocked, null);
        // 다른 회원(me)이 차단한 사람이 참가해 있어도, 비로그인에게는 차단 여부를 계산하지 않음
        memberBlockRepository.save(MemberBlock.builder().blocker(me).blocked(blocked).build());
        flushAndClear();

        // memberId 자리에 null (비로그인)
        List<CrewSummary> crews = crewRepository.searchCrews(null, yeouido.getId(), LOCATION_CODE, "", NOW, NOW, null, false,
                PageRequest.of(0, 10, CrewSort.START_ASC.toSort())).getContent();

        assertThat(crews).extracting(CrewSummary::crewId).containsExactly(crew.getId());
        assertThat(crews.getFirst().hasBlockedParticipant()).isFalse();
    }

    @Test
    @DisplayName("참가확정시간(출발 confirmMinute 분 전)이 지난 모임은 모집이 끝나서 뺀다")
    void search_excludeAfterConfirmDeadline() {
        // 기본 참가확정시간 30분: 20분 뒤 출발이면 이미 마감, 40분 뒤 출발이면 아직 모집 중
        saveCrew(yeouido, "마감된 런", NOW.plusMinutes(20), 4);
        Crew open = saveCrew(yeouido, "모집 중인 런", NOW.plusMinutes(40), 4);
        // 참가확정시간 10분: 20분 뒤 출발이어도 아직 모집 중
        Crew shortConfirm = crewRepository.save(Crew.builder()
                .course(yeouido).name("확정시간 짧은 런").startAt(NOW.plusMinutes(20)).maxParticipants(4).confirmMinute(10)
                .startPoint(yeouido.getStartPoint()).endPoint(yeouido.getEndPoint())
                .build());

        assertThat(search(null, "", null, true).getContent())
                .extracting(CrewSummary::crewId).containsExactly(shortConfirm.getId(), open.getId());
    }

    @Test
    @DisplayName("START_DESC 면 출발 일시가 늦은 모임부터")
    void search_sortDesc() {
        Crew early = saveCrew(yeouido, "이른 런", NOW.plusHours(1), 4);
        Crew late = saveCrew(yeouido, "늦은 런", NOW.plusHours(5), 4);
        flushAndClear();

        Page<CrewSummary> page = crewRepository.searchCrews(me.getId(), null, LOCATION_CODE, "", NOW, NOW, null, true,
                PageRequest.of(0, 10, CrewSort.START_DESC.toSort()));

        assertThat(page.getContent()).extracting(CrewSummary::crewId).containsExactly(late.getId(), early.getId());
    }

    @Test
    @DisplayName("거리순이면 내 위치에서 모임 출발지가 가까운 모임부터, 거리(m)도 함께 가져온다")
    void search_distance() {
        // 내 위치: 위도 34.010, 경도 125.046. 같은 위도에서 경도 0.001 차이는 약 92m
        Crew far = saveCrewAt(NOW.plusHours(1), 125.035);   // 약 1,014m
        Crew near = saveCrewAt(NOW.plusHours(3), 125.045);  // 약 92m
        Crew middle = saveCrewAt(NOW.plusHours(2), 125.040); // 약 553m
        flushAndClear();

        Page<CrewSummary> page = crewRepository.searchCrewsByDistance(me.getId(), null, LOCATION_CODE, "", NOW, NOW,
                null, true, 34.010, 125.046, PageRequest.of(0, 10, CrewSort.DISTANCE.toSort()));

        assertThat(page.getContent()).extracting(CrewSummary::crewId)
                .containsExactly(near.getId(), middle.getId(), far.getId());
        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent().getFirst().distanceMeters()).isBetween(80.0, 105.0);
        assertThat(page.getContent().getLast().distanceMeters()).isBetween(980.0, 1050.0);
    }

    // 출발지만 코스 위의 다른 지점(위도 34.010, 주어진 경도)으로 정한 모임
    private Crew saveCrewAt(OffsetDateTime startAt, double longitude) {
        return crewRepository.save(Crew.builder()
                .course(yeouido).name("거리 테스트 런").startAt(startAt).maxParticipants(4)
                .startPoint(GeometryUtils.toPoint(new CoordinateRequest(34.010, longitude)))
                .endPoint(yeouido.getEndPoint())
                .build());
    }

    @Test
    @DisplayName("대기화면: 참가 취소한 사람을 빼고 참여 순서대로, 내가 차단한(해제 안 한) 사람만 blocked=true")
    void findWaitingParticipants() {
        Member blocked = saveMember("crew-wait-blocked");
        Member released = saveMember("crew-wait-released");
        Member canceled = saveMember("crew-wait-canceled");
        Crew crew = saveCrew(seokchon, "대기 런", NOW.plusHours(1), 4);
        saveParticipant(crew, released, false, "상쾌한 사슴", NOW.minusMinutes(10), null);
        saveParticipant(crew, me, false, "가벼운 토끼", NOW.minusMinutes(20), null);
        saveParticipant(crew, blocked, true, "달리는 치타", NOW.minusMinutes(30), null);
        saveParticipant(crew, canceled, false, "꾸준한 거북이", NOW.minusMinutes(40), NOW.minusMinutes(5));

        memberBlockRepository.save(MemberBlock.builder().blocker(me).blocked(blocked).build());
        memberBlockRepository.save(MemberBlock.builder().blocker(me).blocked(released).build()).delete();
        flushAndClear();

        List<CrewWaitingParticipant> participants = crewParticipantRepository.findWaitingParticipants(crew.getId(), me.getId());

        assertThat(participants)
                .extracting(CrewWaitingParticipant::nickname, CrewWaitingParticipant::isHost, CrewWaitingParticipant::blocked)
                .containsExactly(
                        tuple("달리는 치타", true, true),
                        tuple("가벼운 토끼", false, false),
                        tuple("상쾌한 사슴", false, false));
    }

    @Test
    @DisplayName("대기화면: 삭제된 모임은 찾지 않고, 찾은 모임은 코스까지 함께 가져온다")
    void findActiveWithCourse() {
        Crew crew = saveCrew(seokchon, "대기 런", NOW.plusHours(1), 4);
        Crew deleted = saveCrew(seokchon, "삭제된 대기 런", NOW.plusHours(2), 4);
        deleted.delete();
        flushAndClear();

        assertThat(crewRepository.findActiveWithCourse(deleted.getId())).isEmpty();
        Crew found = crewRepository.findActiveWithCourse(crew.getId()).orElseThrow();
        assertThat(found.getCourse().getName()).isEqualTo("석촌호수 한 바퀴");
    }

    private void saveParticipant(Crew crew, Member member, boolean isHost, String nickname,
                                 OffsetDateTime joinedAt, OffsetDateTime canceledAt) {
        crewParticipantRepository.save(CrewParticipant.builder()
                .crew(crew).member(member).isHost(isHost).randomNickname(nickname)
                .joinedAt(joinedAt).canceledAt(canceledAt)
                .build());
    }

    private Page<CrewSummary> search(Long courseId, String keyword, OffsetDateTime startTo, boolean includeFull) {
        flushAndClear();
        return crewRepository.searchCrews(me.getId(), courseId, LOCATION_CODE, keyword, NOW, NOW, startTo, includeFull,
                PageRequest.of(0, 10, CrewSort.START_ASC.toSort()));
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private Member saveMember(String loginId) {
        return memberRepository.save(Member.builder()
                .loginId(loginId).password("test").email(loginId + "@test.com").phone("01000000000")
                .build());
    }

    private Course saveCourse(Location location, String name) {
        List<CoordinateRequest> path = List.of(
                new CoordinateRequest(34.010, 125.035),
                new CoordinateRequest(34.010, 125.045)
        );
        return courseRepository.save(Course.builder()
                .member(me)
                .location(location)
                .name(name)
                .sourceType(SourceType.GPS)
                .courseType(CourseType.ONE_WAY)
                .distanceMeters(920)
                .path(GeometryUtils.toLineString(path))
                .startPoint(GeometryUtils.toPoint(path.getFirst()))
                .endPoint(GeometryUtils.toPoint(path.getLast()))
                .thumbnailUrl("https://cdn.test/course/thumb/test.png")
                .build());
    }

    private Crew saveCrew(Course course, String name, OffsetDateTime startAt, int maxParticipants) {
        return crewRepository.save(Crew.builder()
                .course(course).name(name).startAt(startAt).maxParticipants(maxParticipants)
                .startPoint(course.getStartPoint()).endPoint(course.getEndPoint())
                .build());
    }

    private void join(Crew crew, Member member, OffsetDateTime canceledAt) {
        crewParticipantRepository.save(CrewParticipant.builder()
                .crew(crew).member(member).isHost(false).randomNickname("달리는 치타")
                .joinedAt(NOW.minusDays(1)).canceledAt(canceledAt)
                .build());
    }
}
