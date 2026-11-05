package com.runb.api.modules.crew.service;

import static com.runb.api.modules.running.service.RunningRecordService.RUNNING_TIME_LIMIT;
import static com.runb.api.modules.running.service.RunningRecordService.START_OPEN_BEFORE;

import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.running.entity.CompletionStatus;
import com.runb.api.modules.running.entity.RunningRecord;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 모임은 한 번에 하나만 참가할 수 있다 (모임 참가·모임 개설 공통 규칙)
 * 참가 중인 모임이 아직 끝나지 않았으면 새 모임에 참가하거나 모임을 개설할 수 없다.
 * - 끝난 모임 = 그 모임 러닝을 완주(COMPLETED)했거나, 약속 시간 + 4시간(모임 러닝 마감)이 지난 모임
 * - 완주하면 바로 다음 모임에 참가할 수 있고, 미완주·노쇼·포기는 마감이 지나야 풀린다
 * 러닝 기록에는 모임 ID 가 없어서 러닝 종료 검증(RunningRecordService)과 같은 기준으로 그 모임의 기록인지 본다
 * - 같은 코스 + 약속 5분 전 ~ 약속 + 4시간 사이에 시작한 기록 (모임 러닝은 이 범위 밖에서 시작할 수 없다)
 * - 그 시간대에 같은 코스를 모임과 따로 완주한 기록(GPS 코스 기록 등)도 완주로 본다 (드문 경우라 허용)
 * 조회는 참가 중인 모임 1번 + 완주 기록 1번 (모임 수와 무관, 참가 중인 모임이 없으면 1번)
 * 호출하는 쪽(참가·개설)이 회원 행을 잠근 뒤에 불러서, 같은 회원의 동시 요청에도 두 모임에 들어가지 않는다
 */
@Component
@RequiredArgsConstructor
public class OngoingCrewChecker {

    private final CrewParticipantRepository crewParticipantRepository;
    private final RunningRecordRepository runningRecordRepository;
    private final Clock clock;

    /**
     * 끝나지 않은 참가 모임이 있는지 (있으면 새 모임 참가·개설 불가)
     */
    public boolean hasOngoingCrew(Long memberId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        // 마감(약속 + 4시간)이 지나지 않은 참가 모임 = 약속 시각이 지금 - 4시간 보다 늦은 모임
        List<Crew> crews = crewParticipantRepository.findJoinedCrewsStartingAfter(memberId, now.minus(RUNNING_TIME_LIMIT));
        if (crews.isEmpty()) {
            return false;
        }

        // 참가 중인 모임들의 코스·시간대를 모아 완주 기록을 한 번에 조회한다 (getCourse().getId() 는 SQL 을 부르지 않음)
        Set<Long> courseIds = crews.stream().map(crew -> crew.getCourse().getId()).collect(Collectors.toSet());
        OffsetDateTime from = crews.stream().map(Crew::getStartAt).min(Comparator.naturalOrder()).orElseThrow()
                .minus(START_OPEN_BEFORE);
        OffsetDateTime to = crews.stream().map(Crew::getStartAt).max(Comparator.naturalOrder()).orElseThrow()
                .plus(RUNNING_TIME_LIMIT);
        List<RunningRecord> completedRecords = runningRecordRepository
                .findByMemberIdAndCourseIdInAndCompletionStatusAndStartedAtBetweenAndDeletedAtIsNull(
                        memberId, courseIds, CompletionStatus.COMPLETED, from, to);

        // 완주 기록이 없는 모임이 하나라도 있으면 아직 끝나지 않았다
        return crews.stream().anyMatch(crew -> completedRecords.stream().noneMatch(record -> isRecordOf(record, crew)));
    }

    // 러닝 종료 검증과 같은 기준: 같은 코스이고 약속 5분 전 ~ 약속 + 4시간(양 끝 포함) 사이에 시작
    private static boolean isRecordOf(RunningRecord record, Crew crew) {
        return record.getCourse().getId().equals(crew.getCourse().getId())
                && !record.getStartedAt().isBefore(crew.getStartAt().minus(START_OPEN_BEFORE))
                && !record.getStartedAt().isAfter(crew.getStartAt().plus(RUNNING_TIME_LIMIT));
    }
}
