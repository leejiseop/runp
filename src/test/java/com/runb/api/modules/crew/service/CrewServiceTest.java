package com.runb.api.modules.crew.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.crew.dto.CrewCreateRequest;
import com.runb.api.modules.crew.dto.CrewCreateResponse;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CrewServiceTest {

    private static final Long MEMBER_ID = 1L;
    private static final Long COURSE_ID = 12L;
    private static final Long CREW_ID = 101L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime FUTURE_DATE = LocalDateTime.now(SEOUL)
            .plusDays(1).withHour(7).withMinute(30).withSecond(0).withNano(0);
    private static final List<String> NICKNAMES = List.of("달리는 치타", "날쌘 토끼", "질주하는 말", "느긋한 거북이");

    // 프론트에서 코스 위에서 골라 보낸 출발지·도착지
    private static final CoordinateRequest START_POINT = new CoordinateRequest(37.5260, 126.9340);
    private static final CoordinateRequest END_POINT = new CoordinateRequest(37.5300, 126.9420);

    @Mock
    private CrewRepository crewRepository;
    @Mock
    private CrewParticipantRepository crewParticipantRepository;
    @Mock
    private CourseRepository courseRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private MannerscoreRepository mannerscoreRepository;
    @Mock
    private CrewNicknameGenerator crewNicknameGenerator;

    @InjectMocks
    private CrewService crewService;

    private final Course course = Course.builder().id(COURSE_ID).build();
    private final Member member = Member.builder().id(MEMBER_ID).build();

    private CrewCreateRequest request(LocalDateTime crewDate, Integer mannerLimit, Integer maxParticipants,
                                      String goalPace, Integer confirmMinutes) {
        return new CrewCreateRequest(COURSE_ID, "여의도 고구마 런", crewDate, mannerLimit, maxParticipants,
                goalPace, confirmMinutes, START_POINT, END_POINT);
    }

    // 선택값은 모두 비운 요청
    private CrewCreateRequest basicRequest(LocalDateTime crewDate) {
        return request(crewDate, null, null, null, null);
    }

    private void givenCourseAndMember() {
        given(courseRepository.findByIdForUpdate(COURSE_ID)).willReturn(Optional.of(course));
        given(memberRepository.findById(MEMBER_ID)).willReturn(Optional.of(member));
    }

    private void givenSaveSucceeds() {
        given(crewNicknameGenerator.generate(4)).willReturn(NICKNAMES);
        given(crewRepository.save(any(Crew.class))).willAnswer(invocation -> {
            Crew crew = invocation.getArgument(0);
            ReflectionTestUtils.setField(crew, "id", CREW_ID);
            return crew;
        });
    }

    private Crew savedCrew() {
        ArgumentCaptor<Crew> crewCaptor = ArgumentCaptor.forClass(Crew.class);
        verify(crewRepository).save(crewCaptor.capture());
        return crewCaptor.getValue();
    }

    @Test
    @DisplayName("모임을 개설하면 방장이 첫 참가자로 등록되고 첫 번째 닉네임을 받는다")
    void createCrew_success() {
        givenCourseAndMember();
        given(mannerscoreRepository.findByMemberId(MEMBER_ID))
                .willReturn(Optional.of(Mannerscore.builder().score(120).build()));
        given(crewRepository.countByCourse_IdAndStartAtAndDeletedAtIsNull(any(), any())).willReturn(2L);
        givenSaveSucceeds();

        CrewCreateResponse response = crewService.createCrew(MEMBER_ID, request(FUTURE_DATE, 120, 4, "05:30", 15));

        assertThat(response.crewId()).isEqualTo(CREW_ID);
        assertThat(response.courseId()).isEqualTo(COURSE_ID);
        assertThat(response.crewDate()).isEqualTo(FUTURE_DATE);
        assertThat(response.mannerLimit()).isEqualTo(120);
        assertThat(response.maxParticipants()).isEqualTo(4);
        assertThat(response.currentParticipants()).isEqualTo(1);
        assertThat(response.goalPace()).isEqualTo("05:30");
        assertThat(response.nicknameList()).isEqualTo(NICKNAMES);

        Crew crew = savedCrew();
        assertThat(crew.getGoalPaceSeconds()).isEqualTo(330);
        assertThat(crew.getConfirmMinute()).isEqualTo(15);
        assertThat(crew.getStartAt()).isEqualTo(FUTURE_DATE.atZone(SEOUL).toOffsetDateTime());

        ArgumentCaptor<CrewParticipant> participantCaptor = ArgumentCaptor.forClass(CrewParticipant.class);
        verify(crewParticipantRepository).save(participantCaptor.capture());
        assertThat(participantCaptor.getValue().getIsHost()).isTrue();
        assertThat(participantCaptor.getValue().getRandomNickname()).isEqualTo("달리는 치타");
    }

    @Test
    @DisplayName("선택값을 비우면 인원 4명, 참가확정시간 30분, 매너점수·페이스는 제한 없음으로 개설된다")
    void createCrew_defaults() {
        givenCourseAndMember();
        givenSaveSucceeds();

        CrewCreateResponse response = crewService.createCrew(MEMBER_ID, basicRequest(FUTURE_DATE));

        assertThat(response.maxParticipants()).isEqualTo(4);
        assertThat(response.mannerLimit()).isNull();
        assertThat(response.goalPace()).isNull();
        assertThat(savedCrew().getConfirmMinute()).isEqualTo(30);
        verify(mannerscoreRepository, never()).findByMemberId(anyLong());
    }

    @Test
    @DisplayName("출발지·도착지는 프론트에서 보낸 좌표 그대로 저장한다")
    void createCrew_savesMeetingPointsAsReceived() {
        givenCourseAndMember();
        givenSaveSucceeds();

        crewService.createCrew(MEMBER_ID, basicRequest(FUTURE_DATE));

        Crew crew = savedCrew();
        assertThat(crew.getStartPoint()).isEqualTo(GeometryUtils.toPoint(START_POINT));
        assertThat(crew.getEndPoint()).isEqualTo(GeometryUtils.toPoint(END_POINT));
    }

    @Test
    @DisplayName("참가확정시간이 5분 단위가 아니면 400")
    void createCrew_confirmMinutesNotFiveMinuteUnit() {
        assertThatThrownBy(() -> crewService.createCrew(MEMBER_ID, request(FUTURE_DATE, null, null, null, 7)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("참가확정시간은 5분 단위로 설정할 수 있습니다.");
    }

    @Test
    @DisplayName("출발 시간이 5분 단위가 아니면 400")
    void createCrew_notFiveMinuteUnit() {
        assertThatThrownBy(() -> crewService.createCrew(MEMBER_ID, basicRequest(FUTURE_DATE.withMinute(32))))
                .isInstanceOf(BadRequestException.class);
        verify(crewRepository, never()).save(any());
    }

    @Test
    @DisplayName("출발 시간이 과거면 400")
    void createCrew_pastTime() {
        assertThatThrownBy(() -> crewService.createCrew(MEMBER_ID, basicRequest(FUTURE_DATE.minusDays(2))))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("최대 인원이 상한(4명)을 넘으면 400")
    void createCrew_overMaxParticipants() {
        assertThatThrownBy(() -> crewService.createCrew(MEMBER_ID, request(FUTURE_DATE, null, 5, null, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("최대 인원은 4명까지 설정할 수 있습니다.");
    }

    @Test
    @DisplayName("매너점수 제한이 본인 매너점수보다 높으면 400")
    void createCrew_mannerLimitOverMyScore() {
        givenCourseAndMember();
        given(mannerscoreRepository.findByMemberId(MEMBER_ID))
                .willReturn(Optional.of(Mannerscore.builder().score(120).build()));

        assertThatThrownBy(() -> crewService.createCrew(MEMBER_ID, request(FUTURE_DATE, 130, null, null, null)))
                .isInstanceOf(BadRequestException.class);
        verify(crewRepository, never()).save(any());
    }

    @Test
    @DisplayName("매너점수 데이터가 없으면 기본 100점으로 보고 검사한다")
    void createCrew_noMannerscoreUsesBaseScore() {
        givenCourseAndMember();
        given(mannerscoreRepository.findByMemberId(MEMBER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> crewService.createCrew(MEMBER_ID, request(FUTURE_DATE, 101, null, null, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("매너점수 제한은 본인 매너점수(100)보다 높게 설정할 수 없습니다.");
    }

    @Test
    @DisplayName("목표 페이스가 00:00 이면 400")
    void createCrew_zeroPace() {
        assertThatThrownBy(() -> crewService.createCrew(MEMBER_ID, request(FUTURE_DATE, null, null, "00:00", null)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("존재하지 않는 코스면 404")
    void createCrew_courseNotFound() {
        given(courseRepository.findByIdForUpdate(COURSE_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> crewService.createCrew(MEMBER_ID, basicRequest(FUTURE_DATE)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("동일 코스·동일 출발 시간에 모임이 이미 3개면 409")
    void createCrew_tooManyCrewsAtSameTime() {
        givenCourseAndMember();
        OffsetDateTime startAt = FUTURE_DATE.atZone(SEOUL).toOffsetDateTime();
        given(crewRepository.countByCourse_IdAndStartAtAndDeletedAtIsNull(COURSE_ID, startAt)).willReturn(3L);

        assertThatThrownBy(() -> crewService.createCrew(MEMBER_ID, basicRequest(FUTURE_DATE)))
                .isInstanceOf(ConflictException.class);
        verify(crewRepository, never()).save(any());
    }
}
