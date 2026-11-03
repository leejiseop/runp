package com.runb.api.modules.running.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.GeometryUtils;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.entity.CrewParticipantId;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.course.repository.CourseRepository;
import com.runb.api.modules.course.service.CourseMatchService;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.running.dto.ActiveRunningRecordResponse;
import com.runb.api.modules.running.dto.RunningFinishRequest;
import com.runb.api.modules.running.dto.RunningFinishResponse;
import com.runb.api.modules.running.dto.RunningReadyResponse;
import com.runb.api.modules.running.dto.RunningStartRequest;
import com.runb.api.modules.running.dto.RunningStartResponse;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import com.runb.api.modules.running.repository.CrewSchedule;
import com.runb.api.modules.running.repository.RecordCrew;
import com.runb.api.modules.running.repository.RunningCrewScheduleRepository;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RunningRecordServiceTest {

    private static final Long CREW_ID = 1L;
    private static final Long COURSE_ID = 1L;
    private static final Long MEMBER_ID = 1L;
    private static final Long OTHER_MEMBER_ID = 2L;
    private static final Long RECORD_ID = 10L;
    private static final double EARTH_RADIUS_METERS = 6_371_008.8;

    // 모임(crew)에 저장된 출발지·도착지 — 서버는 이 좌표로 판정한다
    private static final double START_LAT = 37.510;
    private static final double START_LNG = 127.100;
    private static final double END_LAT = 37.520;
    private static final double END_LNG = 127.110;

    // 요청의 startLatitude·endLatitude 등에 넣는 미끼 좌표 (모임 좌표와 멀리 떨어진 곳)
    // 하위 호환으로 받기만 하고 쓰지 않으므로, 이 값이 판정에 쓰이면 테스트가 깨진다
    private static final double DECOY_LAT = 37.600;
    private static final double DECOY_LNG = 127.200;

    private static final OffsetDateTime CREW_START_AT = OffsetDateTime.parse("2026-11-01T07:00:00+09:00");
    private static final OffsetDateTime DEADLINE = CREW_START_AT.plusHours(4);
    private static final OffsetDateTime STARTED_AT = OffsetDateTime.parse("2026-11-01T07:02:00+09:00");

    @Mock
    private RunningRecordRepository runningRecordRepository;
    @Mock
    private RunningCrewScheduleRepository runningCrewScheduleRepository;
    @Mock
    private CrewRepository crewRepository;
    @Mock
    private CrewParticipantRepository crewParticipantRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private CourseMatchService courseMatchService;  // 경로 완주 판정 (가짜: 테스트마다 true/false를 정해줌)
    @Mock
    private CourseRepository courseRepository;  // 코스 완주 수 +1 (불렀는지 verify로 확인)

    private Course course;
    private Crew crew;
    private Member member;

    @BeforeEach
    void setUp() {
        course = Course.builder().id(COURSE_ID).build();
        crew = Crew.builder().id(CREW_ID).course(course).startAt(CREW_START_AT)
                .startPoint(GeometryUtils.toPoint(new CoordinateRequest(START_LAT, START_LNG)))
                .endPoint(GeometryUtils.toPoint(new CoordinateRequest(END_LAT, END_LNG)))
                .build();
        member = Member.builder().id(MEMBER_ID).build();
    }

    private RunningRecordService serviceAt(OffsetDateTime now) {
        Clock clock = Clock.fixed(now.toInstant(), now.getOffset());
        return new RunningRecordService(runningRecordRepository, runningCrewScheduleRepository,
                crewRepository, crewParticipantRepository, memberRepository, courseMatchService, courseRepository, clock);
    }

    // 같은 경도에서 위도만 올리면 하버사인 거리 = 반지름 × 위도 차(라디안)
    private static double latNorthOf(double lat, double meters) {
        return lat + Math.toDegrees(meters / EARTH_RADIUS_METERS);
    }

    private static CrewSchedule schedule(Long courseId, OffsetDateTime startAt) {
        return schedule(courseId, startAt, END_LAT, END_LNG);
    }

    private static CrewSchedule schedule(Long courseId, OffsetDateTime startAt, Double endLatitude, Double endLongitude) {
        return schedule(courseId, startAt, START_LAT, START_LNG, endLatitude, endLongitude, null);
    }

    // 모임 일정 (native 조회 결과 흉내). 출발지·도착지는 모임에 저장된 좌표, deletedAt 은 모임 삭제 시각
    private static CrewSchedule schedule(Long courseId, OffsetDateTime startAt, Double startLatitude, Double startLongitude,
                                         Double endLatitude, Double endLongitude, OffsetDateTime deletedAt) {
        return new CrewSchedule() {
            @Override
            public Long getCourseId() {
                return courseId;
            }

            @Override
            public Instant getStartAt() {
                return startAt == null ? null : startAt.toInstant();
            }

            @Override
            public Double getStartLatitude() {
                return startLatitude;
            }

            @Override
            public Double getStartLongitude() {
                return startLongitude;
            }

            @Override
            public Double getEndLatitude() {
                return endLatitude;
            }

            @Override
            public Double getEndLongitude() {
                return endLongitude;
            }

            @Override
            public Instant getDeletedAt() {
                return deletedAt == null ? null : deletedAt.toInstant();
            }
        };
    }

    @Nested
    @DisplayName("러닝 준비 정보")
    class Ready {

        // 약속 10분 전에 준비 화면을 연다
        private final OffsetDateTime now = CREW_START_AT.minusMinutes(10);

        private static final String MY_NICKNAME = "달리는 치타";

        // 이 모임의 내 참가 행 (canceledAt 이 있으면 참가 취소)
        private void givenParticipant(OffsetDateTime canceledAt) {
            CrewParticipant me = CrewParticipant.builder()
                    .crew(crew).member(member).isHost(false).randomNickname(MY_NICKNAME)
                    .joinedAt(CREW_START_AT.minusDays(1)).canceledAt(canceledAt)
                    .build();
            given(crewParticipantRepository.findById(new CrewParticipantId(CREW_ID, MEMBER_ID)))
                    .willReturn(Optional.of(me));
        }

        private void givenParticipant(boolean participant) {
            if (participant) {
                givenParticipant((OffsetDateTime) null);
            } else {
                given(crewParticipantRepository.findById(new CrewParticipantId(CREW_ID, MEMBER_ID)))
                        .willReturn(Optional.empty());
            }
        }

        @Test
        @DisplayName("참가자는 약속·시작 가능·마감 시각, 출발·도착 좌표, 반경, 서버 시각, 내 모임 닉네임을 받는다 (판정 상수와 같은 값)")
        void success() {
            given(runningCrewScheduleRepository.findSchedule(CREW_ID))
                    .willReturn(Optional.of(schedule(COURSE_ID, CREW_START_AT)));
            givenParticipant(true);

            RunningReadyResponse response = serviceAt(now).getReady(CREW_ID, MEMBER_ID);

            assertThat(response.crewId()).isEqualTo(CREW_ID);
            assertThat(response.courseId()).isEqualTo(COURSE_ID);
            assertThat(response.startAt()).isEqualTo(CREW_START_AT);
            assertThat(response.startOpensAt()).isEqualTo(CREW_START_AT.minus(RunningRecordService.START_OPEN_BEFORE));
            assertThat(response.finishDeadlineAt()).isEqualTo(CREW_START_AT.plus(RunningRecordService.RUNNING_TIME_LIMIT));
            assertThat(response.startPoint().latitude()).isEqualTo(START_LAT);
            assertThat(response.startPoint().longitude()).isEqualTo(START_LNG);
            assertThat(response.endPoint().latitude()).isEqualTo(END_LAT);
            assertThat(response.endPoint().longitude()).isEqualTo(END_LNG);
            assertThat(response.allowedRadiusMeters()).isEqualTo(15);
            assertThat(response.finishRadiusMeters()).isEqualTo(15);
            assertThat(response.serverTime()).isEqualTo(now);
            assertThat(response.myNickname()).isEqualTo(MY_NICKNAME);
            // 준비 정보는 기록을 만들지 않는다
            verify(runningRecordRepository, never()).save(any());
        }

        @Test
        @DisplayName("참가자가 아니면 403")
        void notParticipant_forbidden() {
            given(runningCrewScheduleRepository.findSchedule(CREW_ID))
                    .willReturn(Optional.of(schedule(COURSE_ID, CREW_START_AT)));
            givenParticipant(false);

            assertThatThrownBy(() -> serviceAt(now).getReady(CREW_ID, MEMBER_ID))
                    .isInstanceOf(ForbiddenException.class);
        }

        @Test
        @DisplayName("참가를 취소한 사람은 참가 행이 남아 있어도 403")
        void canceledParticipant_forbidden() {
            given(runningCrewScheduleRepository.findSchedule(CREW_ID))
                    .willReturn(Optional.of(schedule(COURSE_ID, CREW_START_AT)));
            givenParticipant(CREW_START_AT.minusHours(2));

            assertThatThrownBy(() -> serviceAt(now).getReady(CREW_ID, MEMBER_ID))
                    .isInstanceOf(ForbiddenException.class);
        }

        @Test
        @DisplayName("모임이 없으면 404")
        void crewNotFound() {
            given(runningCrewScheduleRepository.findSchedule(CREW_ID)).willReturn(Optional.empty());

            assertThatThrownBy(() -> serviceAt(now).getReady(CREW_ID, MEMBER_ID))
                    .isInstanceOf(NotFoundException.class);
            verify(crewParticipantRepository, never()).findById(any());
        }

        @Test
        @DisplayName("삭제된 모임이면 404 (종료와 달리 준비 정보는 막는다)")
        void deletedCrew_notFound() {
            given(runningCrewScheduleRepository.findSchedule(CREW_ID))
                    .willReturn(Optional.of(schedule(COURSE_ID, CREW_START_AT, START_LAT, START_LNG, END_LAT, END_LNG,
                            CREW_START_AT.minusDays(1))));

            assertThatThrownBy(() -> serviceAt(now).getReady(CREW_ID, MEMBER_ID))
                    .isInstanceOf(NotFoundException.class);
        }

        @Test
        @DisplayName("출발지 좌표가 없는 모임이면 400")
        void missingStartPoint_badRequest() {
            given(runningCrewScheduleRepository.findSchedule(CREW_ID))
                    .willReturn(Optional.of(schedule(COURSE_ID, CREW_START_AT, null, null, END_LAT, END_LNG, null)));
            givenParticipant(true);

            assertThatThrownBy(() -> serviceAt(now).getReady(CREW_ID, MEMBER_ID))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessage(RunningRecordService.CREW_POINT_MISSING_MESSAGE);
        }

        @Test
        @DisplayName("약속 시간이 없는 모임이면 400")
        void missingStartAt_badRequest() {
            given(runningCrewScheduleRepository.findSchedule(CREW_ID))
                    .willReturn(Optional.of(schedule(COURSE_ID, null, START_LAT, START_LNG, END_LAT, END_LNG, null)));
            givenParticipant(true);

            assertThatThrownBy(() -> serviceAt(now).getReady(CREW_ID, MEMBER_ID))
                    .isInstanceOf(BadRequestException.class);
        }
    }

    @Nested
    @DisplayName("러닝 시작")
    class Start {

        private final RunningStartRequest atStart = startRequest(START_LAT, START_LNG);

        // 요청 출발지는 미끼 좌표 → 판정은 모임 출발지(START_LAT, START_LNG)로 한다
        private RunningStartRequest startRequest(double latitude, double longitude) {
            return new RunningStartRequest(latitude, longitude, DECOY_LAT, DECOY_LNG);
        }

        // 참가자 확인을 통과하면 회원 행을 잠근다 (같은 회원의 시작·종료·포기를 한 번에 하나씩)
        private void givenParticipant() {
            given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
            given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_ID))
                    .willReturn(true);
            given(memberRepository.findByIdForUpdate(MEMBER_ID)).willReturn(Optional.of(member));
        }

        private void givenStartable() {
            givenParticipant();
            given(runningRecordRepository.save(any(RunningRecord.class))).willAnswer(invocation -> invocation.getArgument(0));
        }

        @Test
        @DisplayName("진행 중 기록을 확인하기 전에 회원 행을 잠그고, 잠근 회원으로 기록을 저장한다")
        void locksMemberBeforeCheck() {
            givenStartable();

            serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, atStart);

            InOrder order = inOrder(memberRepository, runningRecordRepository);
            order.verify(memberRepository).findByIdForUpdate(MEMBER_ID);
            order.verify(runningRecordRepository).existsByMember_IdAndEndedAtIsNullAndDeletedAtIsNull(MEMBER_ID);
            verify(memberRepository, never()).findById(any());
        }

        @Test
        @DisplayName("약속 시간 정확히 5분 전에는 시작할 수 있고, 마감 시각은 약속 시간 + 4시간이다")
        void exactlyFiveMinutesBefore_success() {
            givenStartable();
            OffsetDateTime now = CREW_START_AT.minusMinutes(5);

            RunningStartResponse response = serviceAt(now).start(CREW_ID, MEMBER_ID, atStart);

            assertThat(response.startedAt()).isEqualTo(now);
            assertThat(response.crewId()).isEqualTo(CREW_ID);
            assertThat(response.finishDeadlineAt()).isEqualTo(DEADLINE);
            assertThat(response.distanceToStartMeters()).isZero();
        }

        @Test
        @DisplayName("기록은 모임의 코스로 저장한다")
        void savesCrewCourse() {
            givenStartable();

            serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, atStart);

            verify(runningRecordRepository).save(org.mockito.ArgumentMatchers.argThat(record ->
                    record.getCourse() == course && record.getMember() == member && record.getElapsedSeconds() == 0));
        }

        @Test
        @DisplayName("늦게 시작해도 마감 시각은 개인 시작 시각이 아니라 약속 시간 기준이다")
        void lateStart_deadlineFromCrewStartAt() {
            givenStartable();

            RunningStartResponse response = serviceAt(CREW_START_AT.plusHours(3)).start(CREW_ID, MEMBER_ID, atStart);

            assertThat(response.finishDeadlineAt()).isEqualTo(DEADLINE);
        }

        @Test
        @DisplayName("약속 시간 5분 1초 전에는 시작할 수 없다")
        void beforeFiveMinutes_badRequest() {
            givenParticipant();

            assertThatThrownBy(() -> serviceAt(CREW_START_AT.minusMinutes(5).minusSeconds(1))
                    .start(CREW_ID, MEMBER_ID, atStart))
                    .isInstanceOf(BadRequestException.class);
            verify(runningRecordRepository, never()).save(any());
        }

        @Test
        @DisplayName("마감 시각 정각에는 시작할 수 있다")
        void exactlyDeadline_success() {
            givenStartable();

            RunningStartResponse response = serviceAt(DEADLINE).start(CREW_ID, MEMBER_ID, atStart);

            assertThat(response.startedAt()).isEqualTo(DEADLINE);
        }

        @Test
        @DisplayName("마감 시각이 1초라도 지나면 400")
        void afterDeadline_badRequest() {
            givenParticipant();

            assertThatThrownBy(() -> serviceAt(DEADLINE.plusSeconds(1)).start(CREW_ID, MEMBER_ID, atStart))
                    .isInstanceOf(BadRequestException.class);
            verify(runningRecordRepository, never()).save(any());
        }

        @Test
        @DisplayName("약속 시간이 없는 모임은 시작할 수 없다")
        void noStartAt_badRequest() {
            crew = Crew.builder().id(CREW_ID).course(course).build();
            givenParticipant();

            assertThatThrownBy(() -> serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, atStart))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        @DisplayName("출발지 15m 경계 안(14.999m)이면 시작할 수 있다")
        void justInsideRadius_success() {
            givenStartable();

            RunningStartResponse response = serviceAt(CREW_START_AT)
                    .start(CREW_ID, MEMBER_ID, startRequest(latNorthOf(START_LAT, 14.999), START_LNG));

            assertThat(response.distanceToStartMeters()).isEqualTo(15); // 14.999m를 반올림하면 15
        }

        @Test
        @DisplayName("출발지 15m 경계 밖(15.001m)이면 시작할 수 없다")
        void justOutsideRadius_badRequest() {
            givenParticipant();

            assertThatThrownBy(() -> serviceAt(CREW_START_AT)
                    .start(CREW_ID, MEMBER_ID, startRequest(latNorthOf(START_LAT, 15.001), START_LNG)))
                    .isInstanceOf(BadRequestException.class);
            verify(runningRecordRepository, never()).save(any());
        }

        @Test
        @DisplayName("요청 출발지가 내 위치와 같아도 모임 출발지에서 15m 밖이면 시작할 수 없다")
        void requestStartPointIgnored_badRequest() {
            givenParticipant();
            // 예전 방식(요청 좌표로 판정)이면 거리 0m라 통과했을 요청
            RunningStartRequest request = new RunningStartRequest(DECOY_LAT, DECOY_LNG, DECOY_LAT, DECOY_LNG);

            assertThatThrownBy(() -> serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, request))
                    .isInstanceOf(BadRequestException.class);
            verify(runningRecordRepository, never()).save(any());
        }

        @Test
        @DisplayName("요청에 출발지 좌표가 없어도(null) 모임 출발지 기준으로 시작할 수 있다")
        void requestWithoutStartPoint_success() {
            givenStartable();

            RunningStartResponse response = serviceAt(CREW_START_AT)
                    .start(CREW_ID, MEMBER_ID, new RunningStartRequest(START_LAT, START_LNG, null, null));

            assertThat(response.distanceToStartMeters()).isZero();
        }

        @Test
        @DisplayName("모임에 출발지 좌표가 없으면 400")
        void crewWithoutStartPoint_badRequest() {
            crew = Crew.builder().id(CREW_ID).course(course).startAt(CREW_START_AT).build();
            givenParticipant();

            assertThatThrownBy(() -> serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, atStart))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessage("모임 출발지·도착지 정보가 없습니다.");
            verify(runningRecordRepository, never()).save(any());
        }

        @Test
        @DisplayName("다른 모임을 포함해 안 끝난 기록이 있으면 409 RUNNING_IN_PROGRESS")
        void unfinishedRecordExists_conflict() {
            givenParticipant();
            given(runningRecordRepository.existsByMember_IdAndEndedAtIsNullAndDeletedAtIsNull(MEMBER_ID))
                    .willReturn(true);

            assertThatThrownBy(() -> serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, atStart))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage(RunningRecordService.RUNNING_IN_PROGRESS);
            verify(runningRecordRepository, never()).save(any());
        }

        @Test
        @DisplayName("포기해서 삭제된 기록만 있으면 마감 전에 다시 시작할 수 있다")
        void restartAfterDiscarded_success() {
            // 삭제된 기록은 existsBy...DeletedAtIsNull 에 잡히지 않는다 (DB 동작은 RunningRecordRepositoryTest 에서 확인)
            givenStartable();
            given(runningRecordRepository.existsByMember_IdAndEndedAtIsNullAndDeletedAtIsNull(MEMBER_ID))
                    .willReturn(false);

            RunningStartResponse response = serviceAt(CREW_START_AT.plusMinutes(20)).start(CREW_ID, MEMBER_ID, atStart);

            assertThat(response.startedAt()).isEqualTo(CREW_START_AT.plusMinutes(20));
        }

        @Test
        @DisplayName("모임 참가자가 아니면 403")
        void notParticipant_forbidden() {
            given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));

            assertThatThrownBy(() -> serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, atStart))
                    .isInstanceOf(ForbiddenException.class);
            verify(runningRecordRepository, never()).save(any());
        }

        @Test
        @DisplayName("모임이 없으면 404")
        void crewNotFound() {
            given(crewRepository.findById(CREW_ID)).willReturn(Optional.empty());

            assertThatThrownBy(() -> serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, atStart))
                    .isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    @DisplayName("러닝 종료")
    class Finish {

        private RunningRecord record;

        @BeforeEach
        void setUpRecord() {
            record = RunningRecord.builder()
                    .id(RECORD_ID)
                    .member(member)
                    .course(course)
                    .startedAt(STARTED_AT)
                    .elapsedSeconds(0)
                    .build();
            // 종료도 시작·포기와 같은 회원 잠금을 먼저 건다
            lenient().when(memberRepository.findByIdForUpdate(MEMBER_ID)).thenReturn(Optional.of(member));
            lenient().when(memberRepository.findByIdForUpdate(OTHER_MEMBER_ID))
                    .thenReturn(Optional.of(Member.builder().id(OTHER_MEMBER_ID).build()));
        }

        private void givenRecord() {
            given(runningRecordRepository.findByIdAndDeletedAtIsNull(RECORD_ID)).willReturn(Optional.of(record));
        }

        @Test
        @DisplayName("기록을 읽기 전에 회원 행을 잠근다 (종료와 포기가 겹치지 않게)")
        void locksMemberBeforeReadingRecord() {
            givenRecord();
            record.finish(STARTED_AT.plusMinutes(10), 600, 2000, 300, CompletionStatus.INCOMPLETE); // 이미 종료 → 409 로 바로 끝남

            assertThatThrownBy(() -> serviceAt(STARTED_AT.plusMinutes(20))
                    .finish(CREW_ID, RECORD_ID, MEMBER_ID, new RunningFinishRequest(END_LAT, END_LNG, null, null, 600, 2000,
                            List.of(new CoordinateRequest(START_LAT, START_LNG), new CoordinateRequest(END_LAT, END_LNG)))))
                    .isInstanceOf(ConflictException.class);

            InOrder order = inOrder(memberRepository, runningRecordRepository);
            order.verify(memberRepository).findByIdForUpdate(MEMBER_ID);
            order.verify(runningRecordRepository).findByIdAndDeletedAtIsNull(RECORD_ID);
        }

        private void givenStartedRecord() {
            givenRecord();
            given(runningCrewScheduleRepository.findSchedule(CREW_ID))
                    .willReturn(Optional.of(schedule(COURSE_ID, CREW_START_AT)));
        }

        private RunningFinishResponse finishAt(OffsetDateTime now, RunningFinishRequest request) {
            return serviceAt(now).finish(CREW_ID, RECORD_ID, MEMBER_ID, request);
        }

        // 테스트용 경로 (좌표 2개 이상이면 형식 검사 통과. 실제 판정은 courseMatchService 가짜가 대신 정함)
        private final List<CoordinateRequest> path = List.of(
                new CoordinateRequest(START_LAT, START_LNG),
                new CoordinateRequest(END_LAT, END_LNG)
        );

        // 요청 도착지는 미끼 좌표 → 판정은 모임 도착지(END_LAT, END_LNG)로 한다
        private RunningFinishRequest finishRequest(double latitude, double longitude, int elapsedSeconds, int distanceMeters) {
            return new RunningFinishRequest(latitude, longitude, DECOY_LAT, DECOY_LNG, elapsedSeconds, distanceMeters, path);
        }

        private RunningFinishRequest atEnd(int elapsedSeconds, int distanceMeters) {
            return finishRequest(END_LAT, END_LNG, elapsedSeconds, distanceMeters);
        }

        @Test
        @DisplayName("도착지에서 종료하면 완주로 저장하고 평균 페이스(초/km)를 계산한다")
        void atEndPoint_completed() {
            givenStartedRecord();
            given(courseMatchService.isCompleted(eq(COURSE_ID), anyList())).willReturn(true); // 경로도 코스를 지나감
            OffsetDateTime now = STARTED_AT.plusMinutes(31);

            RunningFinishResponse response = finishAt(now, atEnd(1800, 5000));

            assertThat(response.saved()).isTrue();
            assertThat(response.runningRecordId()).isEqualTo(RECORD_ID);
            assertThat(response.crewId()).isEqualTo(CREW_ID);
            assertThat(response.completionStatus()).isEqualTo(CompletionStatus.COMPLETED);
            assertThat(response.averagePaceSeconds()).isEqualTo(360);
            assertThat(response.endedAt()).isEqualTo(now);
            assertThat(record.getElapsedSeconds()).isEqualTo(1800);
            assertThat(record.getDistanceMeters()).isEqualTo(5000);
            assertThat(record.isFinished()).isTrue();
            assertThat(record.getDeletedAt()).isNull();
            // 완주로 판정됐으니 코스 완주 수 +1을 불렀는지 확인
            // [가는 곳] RunningRecordService.finish -> courseRepository.increaseCompletionCount(코스 id)
            // [쓰이는 곳] 코스 상세/목록의 "완주 N회" 숫자
            verify(courseRepository).increaseCompletionCount(COURSE_ID);
        }

        @Test
        @DisplayName("마감 시각 정각에 종료하면 그 시각으로 저장한다")
        void exactlyDeadline_endedAtNow() {
            givenStartedRecord();

            RunningFinishResponse response = finishAt(DEADLINE, atEnd(3600, 5000));

            assertThat(response.saved()).isTrue();
            assertThat(response.endedAt()).isEqualTo(DEADLINE);
        }

        @Test
        @DisplayName("마감 이후에 도착한 종료 요청은 거절하지 않고 종료 시각을 마감 시각으로 맞춰 저장한다")
        void afterDeadline_savedWithDeadline() {
            givenStartedRecord();

            RunningFinishResponse response = finishAt(DEADLINE.plusMinutes(5), atEnd(3600, 5000));

            assertThat(response.saved()).isTrue();
            assertThat(response.endedAt()).isEqualTo(DEADLINE);
            assertThat(record.getEndedAt()).isEqualTo(DEADLINE);
        }

        @Test
        @DisplayName("모임이 soft delete 된 뒤에도 종료할 수 있다 (삭제 여부를 보지 않는 일정 조회 사용)")
        void deletedCrew_stillFinishes() {
            givenStartedRecord();

            RunningFinishResponse response = finishAt(DEADLINE.plusMinutes(5), atEnd(3600, 5000));

            assertThat(response.saved()).isTrue();
            verify(runningCrewScheduleRepository).findSchedule(CREW_ID);
            verify(crewRepository, never()).findById(any());
        }

        @Test
        @DisplayName("마감 이후 요청의 운동 시간 검증은 마감 시각까지의 경과 시간 기준이다")
        void afterDeadline_elapsedCheckedAgainstDeadline() {
            givenStartedRecord();
            int untilDeadline = (int) Duration.between(STARTED_AT, DEADLINE).toSeconds();

            assertThatThrownBy(() -> finishAt(DEADLINE.plusMinutes(5), atEnd(untilDeadline + 61, 5000)))
                    .isInstanceOf(BadRequestException.class);
            assertThat(record.isFinished()).isFalse();
        }

        @Test
        @DisplayName("아주 짧게(50m) 달리고 끝내도 저장한다 (최소 거리 규칙 없음). 완주 판정은 그대로")
        void veryShortDistance_saved() {
            givenStartedRecord();
            given(courseMatchService.isCompleted(eq(COURSE_ID), anyList())).willReturn(false); // 코스를 지나가지 않음
            OffsetDateTime now = STARTED_AT.plusMinutes(1);

            RunningFinishResponse response = finishAt(now, atEnd(30, 50));

            assertThat(response.saved()).isTrue();
            assertThat(response.runningRecordId()).isEqualTo(RECORD_ID);
            assertThat(response.distanceMeters()).isEqualTo(50);
            assertThat(response.averagePaceSeconds()).isEqualTo(600); // 30초 × 1000 ÷ 50m
            assertThat(response.completionStatus()).isEqualTo(CompletionStatus.INCOMPLETE);
            assertThat(response.endedAt()).isEqualTo(now);
            assertThat(record.getDeletedAt()).isNull();
            verify(courseRepository, never()).increaseCompletionCount(any());
        }

        @Test
        @DisplayName("0m로 끝내도 저장하고, 페이스는 0으로 나누지 않고 null")
        void zeroDistance_savedWithoutPace() {
            givenStartedRecord();
            given(courseMatchService.isCompleted(eq(COURSE_ID), anyList())).willReturn(false);

            RunningFinishResponse response = finishAt(STARTED_AT.plusMinutes(1), atEnd(30, 0));

            assertThat(response.saved()).isTrue();
            assertThat(response.averagePaceSeconds()).isNull();
            assertThat(record.getAveragePaceSeconds()).isNull();
            assertThat(record.isFinished()).isTrue();
            assertThat(record.getDeletedAt()).isNull();
        }

        @Test
        @DisplayName("도착지 15m 경계 안(14.999m)이면 완주")
        void justInsideRadius_completed() {
            givenStartedRecord();

            given(courseMatchService.isCompleted(eq(COURSE_ID), anyList())).willReturn(true); // 경로도 코스를 지나감

            RunningFinishResponse response = finishAt(STARTED_AT.plusMinutes(31),
                    finishRequest(latNorthOf(END_LAT, 14.999), END_LNG, 1800, 5000));

            assertThat(response.completionStatus()).isEqualTo(CompletionStatus.COMPLETED);
        }

        @Test
        @DisplayName("도착지 15m 안이어도 경로가 코스와 다르면 완주 불인정, 완주 수는 그대로")
        void arrivedButPathMismatch_incomplete() {
            givenStartedRecord();

            // [가짜 응답] 경로 판정이 "코스를 안 지나감(false)"이라고 답하게 함
            // [부르는 곳] RunningRecordService.finish 안의 courseMatchService.isCompleted(코스 id, 경로)
            given(courseMatchService.isCompleted(eq(COURSE_ID), anyList())).willReturn(false);

            // 도착지 좌표 그대로 (거리 0m)에서 종료 요청
            RunningFinishResponse response = finishAt(STARTED_AT.plusMinutes(31), atEnd(1800, 5000));

            // [돌아오는 것] 기록은 저장되지만 결과는 INCOMPLETE
            assertThat(response.saved()).isTrue();
            assertThat(response.completionStatus()).isEqualTo(CompletionStatus.INCOMPLETE);
            // [확인] 완주가 아니니 완주 수 +1은 부르면 안 됨
            verify(courseRepository, never()).increaseCompletionCount(any());
        }

        @Test
        @DisplayName("도착지 15m 경계 밖(15.001m)이면 거절하지 않고 완주 불인정으로 저장한다")
        void justOutsideRadius_incomplete() {
            givenStartedRecord();

            RunningFinishResponse response = finishAt(STARTED_AT.plusMinutes(31),
                    finishRequest(latNorthOf(END_LAT, 15.001), END_LNG, 1800, 5000));

            assertThat(response.saved()).isTrue();
            assertThat(response.completionStatus()).isEqualTo(CompletionStatus.INCOMPLETE);
            assertThat(record.getAveragePaceSeconds()).isEqualTo(360);

            // 도착 반경 밖이면 경로 판정은 하지 않음
            // [가는 곳] RunningRecordService.finish의 arrivedAtEnd && courseMatchService.isCompleted(...)
            // verify: 가짜 객체가 기억해 둔 "불린 기록"을 확인
            // never: 한 번도 안 불림
            // any(), anyList(): 어떤 값으로든 (코스 번호가 뭐든, 경로가 뭐든)
            // => isCompleted()가 어떤 값으로도 단 한번도 불리지 않았는지 확인
            verify(courseMatchService, never()).isCompleted(any(), anyList());
            // 완주가 아니니 완주 수 +1도 안 함
            verify(courseRepository, never()).increaseCompletionCount(any());
        }

        @Test
        @DisplayName("요청 도착지가 내 위치와 같아도 모임 도착지 15m 밖이면 완주 불인정")
        void requestEndPointIgnored_incomplete() {
            givenStartedRecord();
            // 예전 방식(요청 좌표로 판정)이면 도착지까지 0m라 완주 판정까지 갔을 요청
            RunningFinishRequest request = new RunningFinishRequest(
                    DECOY_LAT, DECOY_LNG, DECOY_LAT, DECOY_LNG, 1800, 5000, path);

            RunningFinishResponse response = finishAt(STARTED_AT.plusMinutes(31), request);

            assertThat(response.saved()).isTrue();
            assertThat(response.completionStatus()).isEqualTo(CompletionStatus.INCOMPLETE);
            assertThat(response.distanceToEndMeters()).isGreaterThan(30);
            verify(courseMatchService, never()).isCompleted(any(), anyList());
        }

        @Test
        @DisplayName("요청에 도착지 좌표가 없어도(null) 모임 도착지 기준으로 완주를 판정한다")
        void requestWithoutEndPoint_completed() {
            givenStartedRecord();
            given(courseMatchService.isCompleted(eq(COURSE_ID), anyList())).willReturn(true);

            RunningFinishResponse response = finishAt(STARTED_AT.plusMinutes(31),
                    new RunningFinishRequest(END_LAT, END_LNG, null, null, 1800, 5000, path));

            assertThat(response.completionStatus()).isEqualTo(CompletionStatus.COMPLETED);
            assertThat(response.distanceToEndMeters()).isZero();
        }

        @Test
        @DisplayName("모임 일정 조회 결과에 도착지 좌표가 없으면 400")
        void crewWithoutEndPoint_badRequest() {
            givenRecord();
            given(runningCrewScheduleRepository.findSchedule(CREW_ID))
                    .willReturn(Optional.of(schedule(COURSE_ID, CREW_START_AT, null, null)));

            assertThatThrownBy(() -> finishAt(STARTED_AT.plusMinutes(31), atEnd(1800, 5000)))
                    .isInstanceOf(BadRequestException.class)
                    .hasMessage("모임 출발지·도착지 정보가 없습니다.");
            assertThat(record.isFinished()).isFalse();
        }

        @Test
        @DisplayName("운동 시간이 경과 시간 + 60초까지는 허용한다")
        void elapsedWithinTolerance_success() {
            givenStartedRecord();

            RunningFinishResponse response = finishAt(STARTED_AT.plusMinutes(30), atEnd(1800 + 60, 5000));

            assertThat(response.elapsedSeconds()).isEqualTo(1860);
        }

        @Test
        @DisplayName("운동 시간이 경과 시간 + 60초보다 길면 400")
        void elapsedOverTolerance_badRequest() {
            givenStartedRecord();

            assertThatThrownBy(() -> finishAt(STARTED_AT.plusMinutes(30), atEnd(1800 + 61, 5000)))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        @DisplayName("모임의 코스와 기록의 코스가 다르면 400")
        void differentCourse_badRequest() {
            givenRecord();
            given(runningCrewScheduleRepository.findSchedule(CREW_ID))
                    .willReturn(Optional.of(schedule(99L, CREW_START_AT)));

            assertThatThrownBy(() -> finishAt(STARTED_AT.plusMinutes(31), atEnd(1800, 5000)))
                    .isInstanceOf(BadRequestException.class);
            assertThat(record.isFinished()).isFalse();
        }

        @Test
        @DisplayName("기록 시작 시각이 그 모임의 시작 가능 시간 밖이면 400 (다른 모임 crewId 로 마감을 늘리는 경우)")
        void startedOutsideCrewWindow_badRequest() {
            givenRecord();
            // 같은 코스지만 약속 시간이 1시간 늦은 모임 → 07:02 시작은 그 모임의 시작 가능 시간(07:55~) 밖
            given(runningCrewScheduleRepository.findSchedule(CREW_ID))
                    .willReturn(Optional.of(schedule(COURSE_ID, CREW_START_AT.plusHours(1))));

            assertThatThrownBy(() -> finishAt(STARTED_AT.plusMinutes(31), atEnd(1800, 5000)))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        @DisplayName("모임이 아예 없으면 404")
        void crewNotFound() {
            givenRecord();

            assertThatThrownBy(() -> finishAt(STARTED_AT.plusMinutes(31), atEnd(1800, 5000)))
                    .isInstanceOf(NotFoundException.class);
        }

        @Test
        @DisplayName("이미 종료한 기록이면 409")
        void alreadyFinished_conflict() {
            givenRecord();
            record.finish(STARTED_AT.plusMinutes(30), 1800, 5000, 360, CompletionStatus.COMPLETED);

            assertThatThrownBy(() -> finishAt(STARTED_AT.plusMinutes(40), atEnd(2400, 6000)))
                    .isInstanceOf(ConflictException.class);
            assertThat(record.getDistanceMeters()).isEqualTo(5000);
        }

        @Test
        @DisplayName("기록이 없거나 정리(soft delete)된 기록이면 404")
        void recordNotFound() {
            assertThatThrownBy(() -> finishAt(STARTED_AT.plusMinutes(31), atEnd(1800, 5000)))
                    .isInstanceOf(NotFoundException.class);
        }

        @Test
        @DisplayName("다른 회원의 기록이면 403")
        void otherMembersRecord_forbidden() {
            givenRecord();

            assertThatThrownBy(() -> serviceAt(STARTED_AT.plusMinutes(31))
                    .finish(CREW_ID, RECORD_ID, OTHER_MEMBER_ID, atEnd(1800, 5000)))
                    .isInstanceOf(ForbiddenException.class);
            assertThat(record.isFinished()).isFalse();
        }
    }

    @Test
    @DisplayName("미종료 기록 정리는 시작 + 4시간 5분 + 유예 10분이 지난 기록을 대상으로 한다")
    void discardUnfinished_cutoff() {
        OffsetDateTime now = OffsetDateTime.parse("2026-11-01T12:00:00+09:00");
        given(runningRecordRepository.softDeleteUnfinishedStartedBefore(
                OffsetDateTime.parse("2026-11-01T07:45:00+09:00"), now)).willReturn(2);

        assertThat(serviceAt(now).discardUnfinishedAfterDeadline()).isEqualTo(2);
    }

    @Nested
    @DisplayName("진행 중 기록 조회·포기")
    class ActiveAndAbandon {

        private RunningRecord unfinished;

        @BeforeEach
        void setUpRecord() {
            Course namedCourse = Course.builder().id(COURSE_ID).name("망원 한강 코스").build();
            unfinished = RunningRecord.builder()
                    .id(RECORD_ID).member(member).course(namedCourse).startedAt(STARTED_AT).elapsedSeconds(0)
                    .build();
        }

        private RecordCrew recordCrew(Long crewId, OffsetDateTime startAt) {
            return new RecordCrew() {
                public Long getCrewId() { return crewId; }
                public Instant getStartAt() { return startAt.toInstant(); }
            };
        }

        @Test
        @DisplayName("진행 중 기록과 그 기록을 시작한 모임·마감 시각을 준다 (모임 찾는 범위: 시작 − 4시간 ~ 시작 + 5분)")
        void active_withCrew() {
            given(runningRecordRepository.findFirstByMember_IdAndEndedAtIsNullAndDeletedAtIsNullOrderByStartedAtDesc(MEMBER_ID))
                    .willReturn(Optional.of(unfinished));
            given(runningCrewScheduleRepository.findCrewOfRecord(
                    MEMBER_ID, COURSE_ID, STARTED_AT.minusHours(4), STARTED_AT.plusMinutes(5)))
                    .willReturn(Optional.of(recordCrew(CREW_ID, CREW_START_AT)));

            ActiveRunningRecordResponse active = serviceAt(STARTED_AT.plusMinutes(30)).getActiveRunningRecord(MEMBER_ID);

            assertThat(active.runningRecordId()).isEqualTo(RECORD_ID);
            assertThat(active.crewId()).isEqualTo(CREW_ID);
            assertThat(active.courseId()).isEqualTo(COURSE_ID);
            assertThat(active.courseName()).isEqualTo("망원 한강 코스");
            assertThat(active.startedAt()).isEqualTo(STARTED_AT);
            assertThat(active.finishDeadlineAt()).isEqualTo(DEADLINE);
        }

        @Test
        @DisplayName("모임을 못 찾으면 crewId 는 null, 마감은 시작 + 4시간 5분 (가장 늦은 경우)")
        void active_crewNotFound() {
            given(runningRecordRepository.findFirstByMember_IdAndEndedAtIsNullAndDeletedAtIsNullOrderByStartedAtDesc(MEMBER_ID))
                    .willReturn(Optional.of(unfinished));
            given(runningCrewScheduleRepository.findCrewOfRecord(any(), any(), any(), any())).willReturn(Optional.empty());

            ActiveRunningRecordResponse active = serviceAt(STARTED_AT.plusMinutes(30)).getActiveRunningRecord(MEMBER_ID);

            assertThat(active.crewId()).isNull();
            assertThat(active.finishDeadlineAt()).isEqualTo(STARTED_AT.plus(RunningRecordService.MAX_RUNNING_WINDOW));
        }

        @Test
        @DisplayName("진행 중 기록이 없으면 null")
        void active_none() {
            given(runningRecordRepository.findFirstByMember_IdAndEndedAtIsNullAndDeletedAtIsNullOrderByStartedAtDesc(MEMBER_ID))
                    .willReturn(Optional.empty());

            assertThat(serviceAt(STARTED_AT).getActiveRunningRecord(MEMBER_ID)).isNull();
        }

        @Test
        @DisplayName("포기하면 회원을 잠그고 기록을 soft delete 한다 (완주 수는 건드리지 않는다)")
        void abandon_success() {
            given(memberRepository.findByIdForUpdate(MEMBER_ID)).willReturn(Optional.of(member));
            given(runningRecordRepository.findByIdAndDeletedAtIsNull(RECORD_ID)).willReturn(Optional.of(unfinished));

            serviceAt(STARTED_AT.plusMinutes(30)).abandon(RECORD_ID, MEMBER_ID);

            assertThat(unfinished.getDeletedAt()).isNotNull();
            InOrder order = inOrder(memberRepository, runningRecordRepository);
            order.verify(memberRepository).findByIdForUpdate(MEMBER_ID);
            order.verify(runningRecordRepository).findByIdAndDeletedAtIsNull(RECORD_ID);
            verify(courseRepository, never()).increaseCompletionCount(any());
            verify(runningRecordRepository, never()).delete(any());
        }

        @Test
        @DisplayName("이미 정리됐거나 없는 기록이면 404 RUNNING_RECORD_NOT_FOUND")
        void abandon_notFound() {
            given(memberRepository.findByIdForUpdate(MEMBER_ID)).willReturn(Optional.of(member));
            given(runningRecordRepository.findByIdAndDeletedAtIsNull(RECORD_ID)).willReturn(Optional.empty());

            assertThatThrownBy(() -> serviceAt(STARTED_AT).abandon(RECORD_ID, MEMBER_ID))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessage(RunningRecordService.RUNNING_RECORD_NOT_FOUND);
        }

        @Test
        @DisplayName("다른 사람 기록이면 403 NOT_MY_RUNNING_RECORD, 지우지 않는다")
        void abandon_notMine() {
            given(memberRepository.findByIdForUpdate(OTHER_MEMBER_ID)).willReturn(Optional.of(Member.builder().id(OTHER_MEMBER_ID).build()));
            given(runningRecordRepository.findByIdAndDeletedAtIsNull(RECORD_ID)).willReturn(Optional.of(unfinished));

            assertThatThrownBy(() -> serviceAt(STARTED_AT).abandon(RECORD_ID, OTHER_MEMBER_ID))
                    .isInstanceOf(ForbiddenException.class)
                    .hasMessage(RunningRecordService.NOT_MY_RUNNING_RECORD);
            assertThat(unfinished.getDeletedAt()).isNull();
        }

        @Test
        @DisplayName("이미 종료한 기록이면 409 RUNNING_ALREADY_FINISHED, 지우지 않는다")
        void abandon_finished() {
            unfinished.finish(STARTED_AT.plusMinutes(30), 1800, 5000, 360, CompletionStatus.COMPLETED);
            given(memberRepository.findByIdForUpdate(MEMBER_ID)).willReturn(Optional.of(member));
            given(runningRecordRepository.findByIdAndDeletedAtIsNull(RECORD_ID)).willReturn(Optional.of(unfinished));

            assertThatThrownBy(() -> serviceAt(STARTED_AT.plusHours(1)).abandon(RECORD_ID, MEMBER_ID))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage(RunningRecordService.RUNNING_ALREADY_FINISHED);
            assertThat(unfinished.getDeletedAt()).isNull();
        }
    }
}
