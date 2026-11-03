package com.runb.api.modules.crew.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.crew.dto.CrewCreateRequest;
import com.runb.api.modules.crew.dto.CrewCreateResponse;
import com.runb.api.modules.crew.dto.CrewListResponse;
import com.runb.api.modules.crew.dto.CrewSort;
import com.runb.api.modules.crew.dto.CrewSummaryResponse;
import com.runb.api.modules.crew.dto.CrewWaitingRoomResponse;
import com.runb.api.modules.crew.dto.RecruitmentStatus;
import com.runb.api.modules.crew.repository.CrewSummary;
import com.runb.api.modules.crew.repository.CrewWaitingParticipant;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import java.time.Clock;
import java.time.LocalDate;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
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
    @Mock
    private Clock clock;

    @InjectMocks
    private CrewService crewService;

    private final Course course = Course.builder().id(COURSE_ID).name("여의도 한강공원 순환 코스").build();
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
        given(memberRepository.findByIdForUpdate(MEMBER_ID)).willReturn(Optional.of(member));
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
        // 요청의 crewName("여의도 고구마 런")이 아니라 코스 이름이 모임 이름이 된다
        assertThat(response.crewName()).isEqualTo("여의도 한강공원 순환 코스");
        assertThat(response.crewDate()).isEqualTo(FUTURE_DATE);
        assertThat(response.mannerLimit()).isEqualTo(120);
        assertThat(response.maxParticipants()).isEqualTo(4);
        assertThat(response.currentParticipants()).isEqualTo(1);
        assertThat(response.goalPace()).isEqualTo("05:30");
        assertThat(response.nicknameList()).isEqualTo(NICKNAMES);

        Crew crew = savedCrew();
        assertThat(crew.getName()).isEqualTo("여의도 한강공원 순환 코스");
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
    @DisplayName("최대 인원 1명이면 방장 혼자인 모임을 만든다 (닉네임도 1개)")
    void createCrew_oneParticipant() {
        givenCourseAndMember();
        given(crewNicknameGenerator.generate(1)).willReturn(List.of("달리는 치타"));
        given(crewRepository.save(any(Crew.class))).willAnswer(invocation -> {
            Crew crew = invocation.getArgument(0);
            ReflectionTestUtils.setField(crew, "id", CREW_ID);
            return crew;
        });

        CrewCreateResponse response = crewService.createCrew(MEMBER_ID, request(FUTURE_DATE, null, 1, null, null));

        assertThat(response.maxParticipants()).isEqualTo(1);
        assertThat(response.currentParticipants()).isEqualTo(1);
        assertThat(response.nicknameList()).containsExactly("달리는 치타");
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

    @Test
    @DisplayName("참가 중인 모임과 출발 시각이 4시간 미만으로 가까우면 409, 방장 참가 행도 만들지 않는다")
    void createCrew_tooCloseToJoinedCrew() {
        givenCourseAndMember();
        OffsetDateTime startAt = FUTURE_DATE.atZone(SEOUL).toOffsetDateTime();
        given(crewParticipantRepository.existsJoinedCrewNear(MEMBER_ID, startAt)).willReturn(true);

        assertThatThrownBy(() -> crewService.createCrew(MEMBER_ID, basicRequest(FUTURE_DATE)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("4시간");
        verify(crewRepository, never()).save(any());
        verify(crewParticipantRepository, never()).save(any());
    }

    // ===== 모임 목록 조회 =====

    private static final OffsetDateTime LIST_NOW = OffsetDateTime.parse("2026-10-24T12:00:00+09:00");

    private void givenNow() {
        given(clock.instant()).willReturn(LIST_NOW.toInstant());
        given(clock.getZone()).willReturn(SEOUL);
    }

    private void givenEmptySearch() {
        given(crewRepository.searchCrews(anyLong(), any(), anyString(), anyString(), any(), any(), any(), anyBoolean(), any()))
                .willReturn(Page.empty());
    }

    private CrewListResponse getCrews(Long courseId, String keyword, LocalDate date, LocalDateTime startAfter) {
        return crewService.getCrews(MEMBER_ID, courseId, null, keyword, date, startAfter, CrewSort.START_ASC, true, 0, 10, null, null);
    }

    @Test
    @DisplayName("모임 목록: DB 값을 서울 시간·mm:ss 페이스·모집 상태로 바꿔서 돌려준다")
    void getCrews_mapsResponse() {
        givenNow();
        CrewSummary full = new CrewSummary(CREW_ID, COURSE_ID, "여의도 고구마 런", "여의도 한강공원 순환 코스",
                "https://example.com/thumb.jpg", "영등포구", OffsetDateTime.parse("2026-10-24T22:30:00Z"),
                60, 4, 4L, 330, true, 30, false);
        CrewSummary recruiting = new CrewSummary(205L, 31L, "퇴근 후 가볍게", "석촌호수 한 바퀴",
                null, "송파구", OffsetDateTime.parse("2026-10-25T19:00:00+09:00"),
                null, 6, 1L, null, false, 30, false);
        // 12:20 출발, 참가 확정 30분 -> 11:50 에 마감. 지금(12:00)은 자리가 있어도 CLOSED
        CrewSummary closed = new CrewSummary(206L, 31L, "점심 런", "석촌호수 한 바퀴",
                null, "송파구", OffsetDateTime.parse("2026-10-24T12:20:00+09:00"),
                null, 4, 1L, null, false, 30, false);
        Pageable pageable = PageRequest.of(0, 10, CrewSort.START_ASC.toSort());
        given(crewRepository.searchCrews(eq(MEMBER_ID), isNull(), eq(""), eq(""), eq(LIST_NOW), any(), isNull(), eq(true), eq(pageable)))
                .willReturn(new PageImpl<>(List.of(full, recruiting, closed), pageable, 3));

        CrewListResponse response = getCrews(null, null, null, null);

        assertThat(response.totalElements()).isEqualTo(3);
        assertThat(response.crews()).extracting(CrewSummaryResponse::recruitmentStatus)
                .containsExactly(RecruitmentStatus.FULL, RecruitmentStatus.RECRUITING, RecruitmentStatus.CLOSED);
        assertThat(response.crews()).extracting(CrewSummaryResponse::joined).containsOnly(false);
        assertThat(response.hasNext()).isFalse();
        CrewSummaryResponse first = response.crews().getFirst();
        assertThat(first.crewDate()).isEqualTo(LocalDateTime.of(2026, 10, 25, 7, 30));
        assertThat(first.goalPace()).isEqualTo("05:30");
        assertThat(first.currentParticipants()).isEqualTo(4);
        assertThat(first.hasBlockedParticipant()).isTrue();
        assertThat(first.recruitmentStatus()).isEqualTo(RecruitmentStatus.FULL);
        CrewSummaryResponse second = response.crews().get(1);
        assertThat(second.goalPace()).isNull();
        assertThat(second.courseThumbnailUrl()).isNull();
        assertThat(second.recruitmentStatus()).isEqualTo(RecruitmentStatus.RECRUITING);
    }

    @Test
    @DisplayName("모임 목록: 첫 페이지면 참가 중인 모임(myCrews)을 출발 + 4시간까지 함께 주고, 다음 페이지·비로그인이면 빈 목록")
    void getCrews_myCrewsOnlyOnFirstPage() {
        givenNow();
        given(crewRepository.searchCrews(any(), any(), anyString(), anyString(), any(), any(), any(), anyBoolean(), any()))
                .willReturn(Page.empty());
        // 30분 전에 출발한 모임 (지금 12:00) + 저녁 모임
        CrewSummary started = new CrewSummary(300L, COURSE_ID, "여의도 고구마 런", "여의도 한강공원 순환 코스",
                null, "영등포구", OffsetDateTime.parse("2026-10-24T11:30:00+09:00"), null, 4, 2L, null, false, 30, true);
        CrewSummary mine = new CrewSummary(301L, COURSE_ID, "여의도 고구마 런", "여의도 한강공원 순환 코스",
                null, "영등포구", OffsetDateTime.parse("2026-10-24T18:00:00+09:00"), null, 4, 2L, null, false, 30, true);
        // 출발 4시간 전(08:00)보다 늦게 출발한 모임을 찾는다
        given(crewRepository.findMyActiveCrews(MEMBER_ID, LIST_NOW.minusHours(4))).willReturn(List.of(started, mine));

        CrewListResponse first = getCrews(null, null, null, null);
        CrewListResponse second = crewService.getCrews(MEMBER_ID, null, null, null, null, null, CrewSort.START_ASC, true, 1, 10, null, null);
        CrewListResponse guest = crewService.getCrews(null, null, null, null, null, null, CrewSort.START_ASC, true, 0, 10, null, null);

        assertThat(first.myCrews())
                .extracting(CrewSummaryResponse::crewId, CrewSummaryResponse::recruitmentStatus)
                .containsExactly(tuple(300L, RecruitmentStatus.CLOSED), tuple(301L, RecruitmentStatus.RECRUITING));
        assertThat(first.myCrews().getFirst().joined()).isTrue();
        assertThat(second.myCrews()).isEmpty();
        assertThat(guest.myCrews()).isEmpty();
        verify(crewRepository).findMyActiveCrews(any(), any());
    }

    @Test
    @DisplayName("모임 목록: 현재 시각 이후만, 검색어는 앞뒤 공백을 뺀다")
    void getCrews_defaultsToNowAndTrimsKeyword() {
        givenNow();
        givenEmptySearch();

        getCrews(null, "  고구마  ", null, null);

        verify(crewRepository).searchCrews(eq(MEMBER_ID), isNull(), eq(""), eq("고구마"), eq(LIST_NOW), eq(LIST_NOW), isNull(),
                eq(true), any());
    }

    @Test
    @DisplayName("모임 목록: date 가 있으면 그날 0시(지난 시각이면 현재)부터 다음 날 0시 전까지")
    void getCrews_dateRange() {
        givenNow();
        givenEmptySearch();

        getCrews(null, null, LocalDate.of(2026, 10, 25), null);
        getCrews(null, null, LocalDate.of(2026, 10, 24), null);

        verify(crewRepository).searchCrews(anyLong(), any(), anyString(), anyString(), eq(LIST_NOW),
                eq(OffsetDateTime.parse("2026-10-25T00:00:00+09:00")), eq(OffsetDateTime.parse("2026-10-26T00:00:00+09:00")),
                anyBoolean(), any());
        verify(crewRepository).searchCrews(anyLong(), any(), anyString(), anyString(), eq(LIST_NOW),
                eq(LIST_NOW), eq(OffsetDateTime.parse("2026-10-25T00:00:00+09:00")),
                anyBoolean(), any());
    }

    @Test
    @DisplayName("모임 목록: startAfter 가 현재보다 나중이면 그 시각부터")
    void getCrews_startAfter() {
        givenNow();
        givenEmptySearch();

        getCrews(null, null, null, LocalDateTime.of(2026, 10, 24, 18, 0));

        verify(crewRepository).searchCrews(anyLong(), any(), anyString(), anyString(), eq(LIST_NOW),
                eq(OffsetDateTime.parse("2026-10-24T18:00:00+09:00")), isNull(), anyBoolean(), any());
    }

    @Test
    @DisplayName("모임 목록: 검색어가 2자 미만이거나 30자 초과면 400")
    void getCrews_invalidKeyword() {
        assertThatThrownBy(() -> getCrews(null, " 고 ", null, null)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> getCrews(null, "가".repeat(31), null, null)).isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("모임 목록: page 가 음수거나 size 가 범위 밖이면 400")
    void getCrews_invalidPage() {
        assertThatThrownBy(() -> crewService.getCrews(MEMBER_ID, null, null, null, null, null, CrewSort.START_ASC, true, -1, 10, null, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> crewService.getCrews(MEMBER_ID, null, null, null, null, null, CrewSort.START_ASC, true, 0, 0, null, null))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> crewService.getCrews(MEMBER_ID, null, null, null, null, null, CrewSort.START_ASC, true, 0, 21, null, null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @DisplayName("모임 목록: courseId 의 코스가 없으면 404")
    void getCrews_courseNotFound() {
        given(courseRepository.existsByIdAndDeletedAtIsNull(COURSE_ID)).willReturn(false);

        assertThatThrownBy(() -> getCrews(COURSE_ID, null, null, null)).isInstanceOf(NotFoundException.class);
        verify(crewRepository, never()).searchCrews(any(), any(), any(), any(), any(), any(), any(), anyBoolean(), any());
    }

    private CrewListResponse getCrewsByDistance(Double latitude, Double longitude) {
        return crewService.getCrews(MEMBER_ID, null, null, null, null, null, CrewSort.DISTANCE, true, 0, 10,
                latitude, longitude);
    }

    @Test
    @DisplayName("모임 목록: 거리순이면 내 위치로 거리순 쿼리를 쓰고 거리(m)를 반올림해서 돌려준다")
    void getCrews_distance() {
        givenNow();
        CrewSummary near = new CrewSummary(CREW_ID, COURSE_ID, "여의도 고구마 런", "여의도 한강공원 순환 코스",
                null, "영등포구", OffsetDateTime.parse("2026-10-25T07:30:00+09:00"),
                null, 4, 1L, null, false, 30, false, 1234.6);
        Pageable pageable = PageRequest.of(0, 10);
        given(crewRepository.searchCrewsByDistance(eq(MEMBER_ID), isNull(), eq(""), eq(""), eq(LIST_NOW), eq(LIST_NOW),
                isNull(), eq(true), eq(37.526), eq(126.934), eq(pageable)))
                .willReturn(new PageImpl<>(List.of(near), pageable, 1));

        CrewListResponse response = getCrewsByDistance(37.526, 126.934);

        assertThat(response.crews().getFirst().distanceMeters()).isEqualTo(1235);
        verify(crewRepository, never()).searchCrews(any(), any(), any(), any(), any(), any(), any(), anyBoolean(), any());
    }

    @Test
    @DisplayName("모임 목록: 출발 일시순이면 거리는 null")
    void getCrews_startSortHasNoDistance() {
        givenNow();
        CrewSummary crew = new CrewSummary(CREW_ID, COURSE_ID, "여의도 고구마 런", "여의도 한강공원 순환 코스",
                null, "영등포구", OffsetDateTime.parse("2026-10-25T07:30:00+09:00"), null, 4, 1L, null, false, 30, false);
        given(crewRepository.searchCrews(anyLong(), any(), anyString(), anyString(), any(), any(), any(), anyBoolean(), any()))
                .willReturn(new PageImpl<>(List.of(crew)));

        assertThat(getCrews(null, null, null, null).crews().getFirst().distanceMeters()).isNull();
    }

    @Test
    @DisplayName("모임 목록: 거리순인데 내 위치가 없거나 범위를 벗어나면 400")
    void getCrews_distanceInvalidPosition() {
        assertThatThrownBy(() -> getCrewsByDistance(null, 126.934)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> getCrewsByDistance(37.526, null)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> getCrewsByDistance(91.0, 126.934)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> getCrewsByDistance(37.526, 181.0)).isInstanceOf(BadRequestException.class);
        verify(crewRepository, never()).searchCrewsByDistance(any(), any(), any(), any(), any(), any(), any(),
                anyBoolean(), anyDouble(), anyDouble(), any());
    }

    private Crew waitingCrew() {
        Course waitingCourse = Course.builder().id(COURSE_ID).name("석촌호수 순환 코스").distanceMeters(2600)
                .thumbnailUrl("https://cdn.test/course/thumb/12.png").build();
        return Crew.builder().id(CREW_ID).course(waitingCourse).name("석촌호수 한 바퀴")
                .startAt(OffsetDateTime.parse("2026-10-24T19:00:00+09:00"))
                .mannerscoreLimit(60).goalPaceSeconds(360).maxParticipants(4).confirmMinute(30)
                .build();
    }

    @Test
    @DisplayName("대기화면: 참여 순서대로 닉네임·방장·본인·차단 여부·매너점수를 주고 시각은 서울 시간으로 바꾼다")
    void getWaitingRoom_success() {
        given(crewRepository.findActiveWithCourse(CREW_ID)).willReturn(Optional.of(waitingCrew()));
        given(crewParticipantRepository.findWaitingParticipants(CREW_ID, MEMBER_ID)).willReturn(List.of(
                new CrewWaitingParticipant(7L, "달리는 치타", true, true, 132),
                new CrewWaitingParticipant(MEMBER_ID, "가벼운 토끼", false, true, 95), // 본인은 차단 여부가 와도 false
                new CrewWaitingParticipant(9L, "꾸준한 거북이", null, false, null))); // 매너점수 기록 없음
        given(clock.instant()).willReturn(OffsetDateTime.parse("2026-10-24T09:12:10Z").toInstant());
        given(clock.getZone()).willReturn(ZoneId.of("UTC"));

        CrewWaitingRoomResponse response = crewService.getWaitingRoom(CREW_ID, MEMBER_ID);

        assertThat(response.serverTime()).isEqualTo(LocalDateTime.of(2026, 10, 24, 18, 12, 10));
        CrewWaitingRoomResponse.CrewInfo crew = response.crew();
        assertThat(crew.crewName()).isEqualTo("석촌호수 한 바퀴");
        assertThat(crew.crewDate()).isEqualTo(LocalDateTime.of(2026, 10, 24, 19, 0));
        assertThat(crew.confirmDeadline()).isEqualTo(LocalDateTime.of(2026, 10, 24, 18, 30));
        assertThat(crew.goalPace()).isEqualTo("06:00");
        assertThat(crew.currentParticipants()).isEqualTo(3);
        assertThat(crew.recruitmentStatus()).isEqualTo(RecruitmentStatus.RECRUITING);
        assertThat(response.course().distanceMeters()).isEqualTo(2600);
        assertThat(response.course().thumbnailUrl()).isEqualTo("https://cdn.test/course/thumb/12.png");
        assertThat(response.participants())
                .extracting(p -> p.nickname(), p -> p.isHost(), p -> p.isMe(), p -> p.isBlocked(), p -> p.mannerScore())
                .containsExactly(
                        tuple("달리는 치타", true, false, true, 132),
                        tuple("가벼운 토끼", false, true, false, 95),
                        tuple("꾸준한 거북이", false, false, false, 100)); // 기록이 없으면 기본 100점
    }

    @Test
    @DisplayName("대기화면: 모임이 없거나 삭제됐으면 404")
    void getWaitingRoom_crewNotFound() {
        given(crewRepository.findActiveWithCourse(CREW_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> crewService.getWaitingRoom(CREW_ID, MEMBER_ID))
                .isInstanceOf(NotFoundException.class).hasMessage("CREW_NOT_FOUND");
        verify(crewParticipantRepository, never()).findWaitingParticipants(anyLong(), anyLong());
    }

    @Test
    @DisplayName("대기화면: 참가자 목록에 내가 없으면(나간 경우 포함) 403")
    void getWaitingRoom_notParticipant() {
        given(crewRepository.findActiveWithCourse(CREW_ID)).willReturn(Optional.of(waitingCrew()));
        given(crewParticipantRepository.findWaitingParticipants(CREW_ID, MEMBER_ID)).willReturn(List.of(
                new CrewWaitingParticipant(7L, "달리는 치타", true, false, 100)));

        assertThatThrownBy(() -> crewService.getWaitingRoom(CREW_ID, MEMBER_ID))
                .isInstanceOf(ForbiddenException.class).hasMessage("NOT_CREW_PARTICIPANT");
    }

    // ===== 참가확정시간 변경 (waitingCrew: 출발 19:00, 참가확정시간 30분) =====

    private Crew givenCrewWithParticipants(CrewWaitingParticipant... participants) {
        Crew crew = waitingCrew();
        given(crewRepository.findActiveByIdForUpdate(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.findWaitingParticipants(CREW_ID, MEMBER_ID)).willReturn(List.of(participants));
        return crew;
    }

    private void givenSeoulNow(String time) {
        given(clock.instant()).willReturn(OffsetDateTime.parse("2026-10-24T" + time + "+09:00").toInstant());
        given(clock.getZone()).willReturn(SEOUL);
    }

    private static CrewWaitingParticipant host() {
        return new CrewWaitingParticipant(MEMBER_ID, "달리는 치타", true, false, 100);
    }

    @Test
    @DisplayName("참가확정시간 변경: 방장이 바꾸면 저장하고 바뀐 마감 시각으로 대기화면을 응답한다")
    void changeConfirmMinutes_success() {
        Crew crew = givenCrewWithParticipants(host(), new CrewWaitingParticipant(9L, "꾸준한 거북이", false, false, 100));
        givenSeoulNow("18:00:00");

        CrewWaitingRoomResponse response = crewService.changeConfirmMinutes(CREW_ID, MEMBER_ID, 10);

        assertThat(crew.getConfirmMinute()).isEqualTo(10);
        assertThat(response.crew().confirmMinutes()).isEqualTo(10);
        assertThat(response.crew().confirmDeadline()).isEqualTo(LocalDateTime.of(2026, 10, 24, 18, 50));
        assertThat(response.participants()).extracting(p -> p.nickname()).containsExactly("달리는 치타", "꾸준한 거북이");
    }

    @Test
    @DisplayName("참가확정시간 변경: 참가확정시간이 지났어도 출발 5분 전보다 이르면 바꿀 수 있다 (패널티 구제)")
    void changeConfirmMinutes_afterDeadline() {
        Crew crew = givenCrewWithParticipants(host());
        givenSeoulNow("18:54:59"); // 마감 18:30 은 지났고 출발 5분 전(18:55) 직전

        crewService.changeConfirmMinutes(CREW_ID, MEMBER_ID, 5);

        assertThat(crew.getConfirmMinute()).isEqualTo(5);
    }

    @Test
    @DisplayName("참가확정시간 변경: 출발 5분 전부터는 409 CONFIRM_CHANGE_CLOSED")
    void changeConfirmMinutes_tooCloseToStart() {
        Crew crew = givenCrewWithParticipants(host());
        givenSeoulNow("18:55:00");

        assertThatThrownBy(() -> crewService.changeConfirmMinutes(CREW_ID, MEMBER_ID, 5))
                .isInstanceOf(ConflictException.class).hasMessage("CONFIRM_CHANGE_CLOSED");
        assertThat(crew.getConfirmMinute()).isEqualTo(30);
    }

    @Test
    @DisplayName("참가확정시간 변경: 이미 출발했으면 409 CREW_ALREADY_STARTED")
    void changeConfirmMinutes_alreadyStarted() {
        givenCrewWithParticipants(host());
        givenSeoulNow("19:00:00");

        assertThatThrownBy(() -> crewService.changeConfirmMinutes(CREW_ID, MEMBER_ID, 5))
                .isInstanceOf(ConflictException.class).hasMessage("CREW_ALREADY_STARTED");
    }

    @Test
    @DisplayName("참가확정시간 변경: 방장이 아니면 403 NOT_CREW_HOST")
    void changeConfirmMinutes_notHost() {
        Crew crew = givenCrewWithParticipants(
                new CrewWaitingParticipant(7L, "달리는 치타", true, false, 100),
                new CrewWaitingParticipant(MEMBER_ID, "가벼운 토끼", false, false, 100));

        assertThatThrownBy(() -> crewService.changeConfirmMinutes(CREW_ID, MEMBER_ID, 10))
                .isInstanceOf(ForbiddenException.class).hasMessage("NOT_CREW_HOST");
        assertThat(crew.getConfirmMinute()).isEqualTo(30);
    }

    @Test
    @DisplayName("참가확정시간 변경: 참가자가 아니면 403 NOT_CREW_PARTICIPANT")
    void changeConfirmMinutes_notParticipant() {
        givenCrewWithParticipants(new CrewWaitingParticipant(7L, "달리는 치타", true, false, 100));

        assertThatThrownBy(() -> crewService.changeConfirmMinutes(CREW_ID, MEMBER_ID, 10))
                .isInstanceOf(ForbiddenException.class).hasMessage("NOT_CREW_PARTICIPANT");
    }

    @Test
    @DisplayName("참가확정시간 변경: 모임이 없거나 삭제됐으면 404")
    void changeConfirmMinutes_crewNotFound() {
        given(crewRepository.findActiveByIdForUpdate(CREW_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> crewService.changeConfirmMinutes(CREW_ID, MEMBER_ID, 10))
                .isInstanceOf(NotFoundException.class).hasMessage("CREW_NOT_FOUND");
    }

    @Test
    @DisplayName("참가확정시간 변경: 5분 단위가 아니면 400")
    void changeConfirmMinutes_notFiveMinuteUnit() {
        Crew crew = givenCrewWithParticipants(host());
        givenSeoulNow("18:00:00");

        assertThatThrownBy(() -> crewService.changeConfirmMinutes(CREW_ID, MEMBER_ID, 12))
                .isInstanceOf(BadRequestException.class);
        assertThat(crew.getConfirmMinute()).isEqualTo(30);
    }
}
