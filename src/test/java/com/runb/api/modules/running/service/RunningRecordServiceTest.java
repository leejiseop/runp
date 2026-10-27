package com.runb.api.modules.running.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.running.dto.RunningFinishRequest;
import com.runb.api.modules.running.dto.RunningFinishResponse;
import com.runb.api.modules.running.dto.RunningStartResponse;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class RunningRecordServiceTest {

    private static final Long CREW_ID = 1L;
    private static final Long MEMBER_ID = 1L;
    private static final double EARTH_RADIUS_METERS = 6_371_008.8;

    // 출발점과 도착점을 다르게 둬서 서로 헷갈리지 않는지도 확인한다
    private static final double START_LAT = 37.510;
    private static final double START_LNG = 127.100;
    private static final double END_LAT = 37.520;
    private static final double END_LNG = 127.110;

    private static final OffsetDateTime CREW_START_AT = OffsetDateTime.parse("2026-11-01T07:00:00+09:00");
    private static final OffsetDateTime STARTED_AT = OffsetDateTime.parse("2026-11-01T07:02:00+09:00");

    @Mock
    private RunningRecordRepository runningRecordRepository;
    @Mock
    private CrewRepository crewRepository;
    @Mock
    private CrewParticipantRepository crewParticipantRepository;
    @Mock
    private MemberRepository memberRepository;

    private Crew crew;
    private Member member;

    @BeforeEach
    void setUp() {
        Course course = Course.builder()
                .id(1L)
                .startPoint(GeometryUtils.toPoint(new CoordinateRequest(START_LAT, START_LNG)))
                .endPoint(GeometryUtils.toPoint(new CoordinateRequest(END_LAT, END_LNG)))
                .build();
        crew = Crew.builder().id(CREW_ID).course(course).startAt(CREW_START_AT).build();
        member = Member.builder().id(MEMBER_ID).build();
    }

    private RunningRecordService serviceAt(OffsetDateTime now) {
        Clock clock = Clock.fixed(now.toInstant(), now.getOffset());
        return new RunningRecordService(
                runningRecordRepository, crewRepository, crewParticipantRepository, memberRepository, clock);
    }

    private void givenParticipant() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_ID))
                .willReturn(true);
    }

    // 같은 경도에서 위도만 올리면 하버사인 거리 = 반지름 × 위도 차(라디안)
    private static double latNorthOf(double lat, double meters) {
        return lat + Math.toDegrees(meters / EARTH_RADIUS_METERS);
    }

    @Nested
    @DisplayName("러닝 시작")
    class Start {

        private final CoordinateRequest atStart = new CoordinateRequest(START_LAT, START_LNG);

        private void givenStartable() {
            givenParticipant();
            given(memberRepository.findById(MEMBER_ID)).willReturn(Optional.of(member));
        }

        @Test
        @DisplayName("약속 시간 정확히 5분 전에는 시작할 수 있다")
        void exactlyFiveMinutesBefore_success() {
            givenStartable();
            OffsetDateTime now = CREW_START_AT.minusMinutes(5);

            RunningStartResponse response = serviceAt(now).start(CREW_ID, MEMBER_ID, atStart);

            assertThat(response.startedAt()).isEqualTo(now);
            assertThat(response.finishDeadlineAt()).isEqualTo(now.plusHours(4));
            assertThat(response.distanceToStartMeters()).isZero();
            verify(runningRecordRepository).saveAndFlush(any(RunningRecord.class));
        }

        @Test
        @DisplayName("약속 시간 5분 1초 전에는 시작할 수 없다")
        void beforeFiveMinutes_badRequest() {
            givenParticipant();

            assertThatThrownBy(() -> serviceAt(CREW_START_AT.minusMinutes(5).minusSeconds(1))
                    .start(CREW_ID, MEMBER_ID, atStart))
                    .isInstanceOf(BadRequestException.class);
            verify(runningRecordRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("약속 시간이 한참 지나도 시작할 수 있다 (상한 없음)")
        void longAfterStartAt_success() {
            givenStartable();

            RunningStartResponse response = serviceAt(CREW_START_AT.plusHours(3))
                    .start(CREW_ID, MEMBER_ID, atStart);

            assertThat(response.startedAt()).isEqualTo(CREW_START_AT.plusHours(3));
        }

        @Test
        @DisplayName("약속 시간이 없는 모임은 시작할 수 없다")
        void noStartAt_badRequest() {
            crew = Crew.builder().id(CREW_ID).course(crew.getCourse()).build();
            givenParticipant();

            assertThatThrownBy(() -> serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, atStart))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        @DisplayName("출발점 50m 경계 안(49.999m)이면 시작할 수 있다")
        void justInsideRadius_success() {
            givenStartable();
            CoordinateRequest location = new CoordinateRequest(latNorthOf(START_LAT, 49.999), START_LNG);

            RunningStartResponse response = serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, location);

            assertThat(response.distanceToStartMeters()).isEqualTo(50);
        }

        @Test
        @DisplayName("출발점 50m 경계 밖(50.001m)이면 시작할 수 없다")
        void justOutsideRadius_badRequest() {
            givenParticipant();
            CoordinateRequest location = new CoordinateRequest(latNorthOf(START_LAT, 50.001), START_LNG);

            assertThatThrownBy(() -> serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, location))
                    .isInstanceOf(BadRequestException.class);
            verify(runningRecordRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("도착점 근처에서는 시작할 수 없다 (출발점 기준으로 판정)")
        void atEndPoint_badRequest() {
            givenParticipant();

            assertThatThrownBy(() -> serviceAt(CREW_START_AT)
                    .start(CREW_ID, MEMBER_ID, new CoordinateRequest(END_LAT, END_LNG)))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        @DisplayName("이미 시작한 기록이 있으면 409")
        void alreadyStarted_conflict() {
            givenParticipant();
            given(runningRecordRepository.existsByCrew_IdAndMember_IdAndDeletedAtIsNull(CREW_ID, MEMBER_ID))
                    .willReturn(true);

            assertThatThrownBy(() -> serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, atStart))
                    .isInstanceOf(ConflictException.class);
            verify(runningRecordRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("동시에 시작해서 unique 인덱스에 걸리면 409")
        void uniqueViolation_conflict() {
            givenStartable();
            given(runningRecordRepository.saveAndFlush(any(RunningRecord.class)))
                    .willThrow(new DataIntegrityViolationException("uk_running_record_crew_member"));

            assertThatThrownBy(() -> serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, atStart))
                    .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("모임 참가자가 아니면 403")
        void notParticipant_forbidden() {
            given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
            given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_ID))
                    .willReturn(false);

            assertThatThrownBy(() -> serviceAt(CREW_START_AT).start(CREW_ID, MEMBER_ID, atStart))
                    .isInstanceOf(ForbiddenException.class);
            verify(runningRecordRepository, never()).saveAndFlush(any());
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
                    .id(10L)
                    .crew(crew)
                    .member(member)
                    .course(crew.getCourse())
                    .startedAt(STARTED_AT)
                    .elapsedSeconds(0)
                    .build();
        }

        private void givenStartedRecord() {
            givenParticipant();
            given(runningRecordRepository.findByCrew_IdAndMember_IdAndDeletedAtIsNull(CREW_ID, MEMBER_ID))
                    .willReturn(Optional.of(record));
        }

        private RunningFinishRequest atEnd(int elapsedSeconds, int distanceMeters) {
            return new RunningFinishRequest(END_LAT, END_LNG, elapsedSeconds, distanceMeters);
        }

        @Test
        @DisplayName("도착점에서 종료하면 완주로 저장하고 평균 페이스(초/km)를 계산한다")
        void atEndPoint_completed() {
            givenStartedRecord();
            OffsetDateTime now = STARTED_AT.plusMinutes(31);

            RunningFinishResponse response = serviceAt(now).finish(CREW_ID, MEMBER_ID, atEnd(1800, 5000));

            assertThat(response.completionStatus()).isEqualTo(CompletionStatus.COMPLETED);
            assertThat(response.averagePaceSeconds()).isEqualTo(360);
            assertThat(response.endedAt()).isEqualTo(now);
            assertThat(record.getElapsedSeconds()).isEqualTo(1800);
            assertThat(record.getDistanceMeters()).isEqualTo(5000);
            assertThat(record.isFinished()).isTrue();
        }

        @Test
        @DisplayName("시작 후 정확히 4시간에는 종료할 수 있다")
        void exactlyFourHours_success() {
            givenStartedRecord();

            RunningFinishResponse response = serviceAt(STARTED_AT.plusHours(4))
                    .finish(CREW_ID, MEMBER_ID, atEnd(3600, 5000));

            assertThat(response.endedAt()).isEqualTo(STARTED_AT.plusHours(4));
        }

        @Test
        @DisplayName("시작 후 4시간 1초가 지나면 409")
        void afterFourHours_conflict() {
            givenStartedRecord();

            assertThatThrownBy(() -> serviceAt(STARTED_AT.plusHours(4).plusSeconds(1))
                    .finish(CREW_ID, MEMBER_ID, atEnd(3600, 5000)))
                    .isInstanceOf(ConflictException.class);
            assertThat(record.isFinished()).isFalse();
        }

        @Test
        @DisplayName("정확히 1km면 종료할 수 있다")
        void exactlyOneKilometer_success() {
            givenStartedRecord();

            RunningFinishResponse response = serviceAt(STARTED_AT.plusMinutes(10))
                    .finish(CREW_ID, MEMBER_ID, atEnd(500, 1000));

            assertThat(response.distanceMeters()).isEqualTo(1000);
            assertThat(response.averagePaceSeconds()).isEqualTo(500);
        }

        @Test
        @DisplayName("1km 미만(999m)이면 종료할 수 없다")
        void underOneKilometer_badRequest() {
            givenStartedRecord();

            assertThatThrownBy(() -> serviceAt(STARTED_AT.plusMinutes(10))
                    .finish(CREW_ID, MEMBER_ID, atEnd(500, 999)))
                    .isInstanceOf(BadRequestException.class);
            assertThat(record.isFinished()).isFalse();
        }

        @Test
        @DisplayName("도착점 50m 경계 안(49.999m)이면 완주")
        void justInsideRadius_completed() {
            givenStartedRecord();
            RunningFinishRequest request = new RunningFinishRequest(latNorthOf(END_LAT, 49.999), END_LNG, 1800, 5000);

            RunningFinishResponse response = serviceAt(STARTED_AT.plusMinutes(31)).finish(CREW_ID, MEMBER_ID, request);

            assertThat(response.completionStatus()).isEqualTo(CompletionStatus.COMPLETED);
        }

        @Test
        @DisplayName("도착점 50m 경계 밖(50.001m)이면 거절하지 않고 완주 불인정으로 저장한다")
        void justOutsideRadius_incomplete() {
            givenStartedRecord();
            RunningFinishRequest request = new RunningFinishRequest(latNorthOf(END_LAT, 50.001), END_LNG, 1800, 5000);

            RunningFinishResponse response = serviceAt(STARTED_AT.plusMinutes(31)).finish(CREW_ID, MEMBER_ID, request);

            assertThat(response.completionStatus()).isEqualTo(CompletionStatus.INCOMPLETE);
            assertThat(record.isFinished()).isTrue();
            assertThat(record.getAveragePaceSeconds()).isEqualTo(360);
        }

        @Test
        @DisplayName("출발점에서 종료하면 완주 불인정 (도착점 기준으로 판정)")
        void atStartPoint_incomplete() {
            givenStartedRecord();
            RunningFinishRequest request = new RunningFinishRequest(START_LAT, START_LNG, 1800, 5000);

            RunningFinishResponse response = serviceAt(STARTED_AT.plusMinutes(31)).finish(CREW_ID, MEMBER_ID, request);

            assertThat(response.completionStatus()).isEqualTo(CompletionStatus.INCOMPLETE);
        }

        @Test
        @DisplayName("운동 시간이 경과 시간 + 60초까지는 허용한다")
        void elapsedWithinTolerance_success() {
            givenStartedRecord();
            Duration wall = Duration.ofMinutes(30);

            RunningFinishResponse response = serviceAt(STARTED_AT.plus(wall))
                    .finish(CREW_ID, MEMBER_ID, atEnd((int) wall.toSeconds() + 60, 5000));

            assertThat(response.elapsedSeconds()).isEqualTo(1860);
        }

        @Test
        @DisplayName("운동 시간이 경과 시간 + 60초보다 길면 400")
        void elapsedOverTolerance_badRequest() {
            givenStartedRecord();
            Duration wall = Duration.ofMinutes(30);

            assertThatThrownBy(() -> serviceAt(STARTED_AT.plus(wall))
                    .finish(CREW_ID, MEMBER_ID, atEnd((int) wall.toSeconds() + 61, 5000)))
                    .isInstanceOf(BadRequestException.class);
        }

        @Test
        @DisplayName("이미 종료한 기록이면 409")
        void alreadyFinished_conflict() {
            givenStartedRecord();
            record.finish(STARTED_AT.plusMinutes(30), 1800, 5000, 360, CompletionStatus.COMPLETED);

            assertThatThrownBy(() -> serviceAt(STARTED_AT.plusMinutes(40))
                    .finish(CREW_ID, MEMBER_ID, atEnd(2400, 6000)))
                    .isInstanceOf(ConflictException.class);
            assertThat(record.getDistanceMeters()).isEqualTo(5000);
        }

        @Test
        @DisplayName("시작한 기록이 없으면 404")
        void notStarted_notFound() {
            givenParticipant();

            assertThatThrownBy(() -> serviceAt(STARTED_AT.plusMinutes(31))
                    .finish(CREW_ID, MEMBER_ID, atEnd(1800, 5000)))
                    .isInstanceOf(NotFoundException.class);
        }

        @Test
        @DisplayName("모임 참가자가 아니면 403")
        void notParticipant_forbidden() {
            given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));

            assertThatThrownBy(() -> serviceAt(STARTED_AT.plusMinutes(31))
                    .finish(CREW_ID, MEMBER_ID, atEnd(1800, 5000)))
                    .isInstanceOf(ForbiddenException.class);
        }
    }
}
