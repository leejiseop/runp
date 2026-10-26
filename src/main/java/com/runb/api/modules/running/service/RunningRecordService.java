package com.runb.api.modules.running.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.global.util.DistanceUtils;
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
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모임 러닝 시작·종료.
 * 타이머·일시정지·재개는 프론트가 관리하고, 서버는 시작과 종료 시점의 시간·위치만 검증한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RunningRecordService {

    // 출발점·도착점에서 이 거리(m) 안이어야 시작, 완주 인정
    static final double ALLOWED_RADIUS_METERS = 50;
    // 약속 시간 이만큼 전부터 시작 가능 (상한 없음)
    static final Duration START_OPEN_BEFORE = Duration.ofMinutes(5);
    // 시작 후 이 시간 안에만 종료 가능
    static final Duration FINISH_TIME_LIMIT = Duration.ofHours(4);
    static final int MIN_FINISH_DISTANCE_METERS = 1000;
    // 프론트 운동 시간이 서버가 잰 경과 시간보다 이만큼(초)까지는 길어도 허용 (네트워크 지연 등)
    static final long ELAPSED_TOLERANCE_SECONDS = 60;

    private final RunningRecordRepository runningRecordRepository;
    private final CrewRepository crewRepository;
    private final CrewParticipantRepository crewParticipantRepository;
    private final MemberRepository memberRepository;
    private final Clock clock;

    @Transactional
    public RunningStartResponse start(Long crewId, Long memberId, CoordinateRequest location) {
        Crew crew = findCrew(crewId);
        validateParticipant(crew, memberId);

        if (runningRecordRepository.existsByCrew_IdAndMember_IdAndDeletedAtIsNull(crewId, memberId)) {
            throw new ConflictException("이미 시작한 러닝 기록이 있습니다.");
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        validateStartTime(crew, now);

        // TODO: 모임 출발점(MTG-05)이 생기면 코스 출발점 대신 모임 출발점으로 교체
        Course course = crew.getCourse();
        double distanceToStart = DistanceUtils.haversineMeters(location.latitude(), location.longitude(), course.getStartPoint());
        if (distanceToStart > ALLOWED_RADIUS_METERS) {
            throw new BadRequestException("출발점 50m 이내에서만 시작할 수 있습니다.");
        }

        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));

        RunningRecord record = RunningRecord.builder()
                .crew(crew)
                .member(member)
                .course(course)
                .startedAt(now)
                .elapsedSeconds(0)
                .build();

        try {
            // 동시에 두 번 시작하면 unique 인덱스(uk_running_record_crew_member)에서 걸린다
            runningRecordRepository.saveAndFlush(record);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("이미 시작한 러닝 기록이 있습니다.");
        }

        return RunningStartResponse.of(record, now.plus(FINISH_TIME_LIMIT), distanceToStart);
    }

    @Transactional
    public RunningFinishResponse finish(Long crewId, Long memberId, RunningFinishRequest request) {
        Crew crew = findCrew(crewId);
        validateParticipant(crew, memberId);

        RunningRecord record = runningRecordRepository.findByCrew_IdAndMember_IdAndDeletedAtIsNull(crewId, memberId)
                .orElseThrow(() -> new NotFoundException("시작한 러닝 기록이 없습니다."));
        if (record.isFinished()) {
            throw new ConflictException("이미 종료한 러닝 기록입니다.");
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        if (now.isAfter(record.getStartedAt().plus(FINISH_TIME_LIMIT))) {
            throw new ConflictException("시작 후 4시간이 지나 종료할 수 없습니다.");
        }

        long wallClockSeconds = Duration.between(record.getStartedAt(), now).toSeconds();
        if (request.elapsedSeconds() > wallClockSeconds + ELAPSED_TOLERANCE_SECONDS) {
            throw new BadRequestException("운동 시간이 시작 후 지난 시간보다 깁니다.");
        }

        if (request.distanceMeters() < MIN_FINISH_DISTANCE_METERS) {
            throw new BadRequestException("1km 이상 달려야 종료할 수 있습니다.");
        }

        // TODO: 모임 도착점(MTG-05)이 생기면 코스 도착점 대신 모임 도착점으로 교체
        double distanceToEnd = DistanceUtils.haversineMeters(
                request.latitude(), request.longitude(), crew.getCourse().getEndPoint());

        // 도착점 밖에서 종료해도 거절하지 않고 완주 불인정으로 저장한다
        // TODO: 경로 기반 완주 판정(CourseMatchService.isCompleted)은 GPS 업로드 담당과 합의 후 추가
        CompletionStatus completionStatus = distanceToEnd <= ALLOWED_RADIUS_METERS
                ? CompletionStatus.COMPLETED
                : CompletionStatus.INCOMPLETE;

        int averagePaceSeconds = (int) Math.round(request.elapsedSeconds() * 1000.0 / request.distanceMeters());

        record.finish(now, request.elapsedSeconds(), request.distanceMeters(), averagePaceSeconds, completionStatus);

        return RunningFinishResponse.of(record, distanceToEnd);
    }

    private Crew findCrew(Long crewId) {
        return crewRepository.findById(crewId)
                .orElseThrow(() -> new NotFoundException("모임을 찾을 수 없습니다."));
    }

    private void validateParticipant(Crew crew, Long memberId) {
        if (!crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(crew.getId(), memberId)) {
            throw new ForbiddenException("모임 참가자만 이용할 수 있습니다.");
        }
    }

    private void validateStartTime(Crew crew, OffsetDateTime now) {
        if (crew.getStartAt() == null) {
            throw new BadRequestException("약속 시간이 정해지지 않은 모임입니다.");
        }
        if (now.isBefore(crew.getStartAt().minus(START_OPEN_BEFORE))) {
            throw new BadRequestException("약속 시간 5분 전부터 시작할 수 있습니다.");
        }
    }
}
