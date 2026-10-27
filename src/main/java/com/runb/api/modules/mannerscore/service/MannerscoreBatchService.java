package com.runb.api.modules.mannerscore.service;

import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerVoteCount;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.mannerscore.repository.MannerscoreVoteRepository;
import com.runb.api.modules.member.repository.MemberRepository;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 받은 매너 평가를 매너 점수(mannerscore)에 반영하는 배치 (MannerscoreScheduler 가 하루 한 번 호출)
 *
 * 점수를 +1, -1 로 고치지 않고, 대상 회원마다 최근 1000개 평가를 다시 세서 덮어쓴다
 * - 1000개 초과분(오래된 평가) 폐기가 자연스럽게 처리된다
 * - 같은 시각으로 여러 번 돌려도 결과가 같다
 */
@Service
@RequiredArgsConstructor
public class MannerscoreBatchService {

    // 점수에 반영하는 최근 평가 수 (명세: 1000개 초과 시 오래된 투표 폐기)
    private static final int MAX_APPLIED_VOTES = 1000;
    // 서버가 꺼져 배치를 건너뛴 날이 있어도 반영되도록, 최근 며칠 동안 평가받은 회원을 다시 계산한다
    private static final Duration RECALCULATION_WINDOW = Duration.ofDays(7);

    private final MannerscoreRepository mannerscoreRepository;
    private final MannerscoreVoteRepository mannerscoreVoteRepository;
    private final MemberRepository memberRepository;

    /**
     * appliedBefore 이전에 받은 평가를 점수에 반영한다
     *
     * @param appliedBefore 이 시각 이전 평가까지만 반영 (이후 평가는 다음 배치로 미룬다)
     * @return 점수를 다시 계산한 회원 수
     */
    @Transactional
    public int applyVotes(OffsetDateTime appliedBefore) {
        List<Long> targetIds = mannerscoreVoteRepository.findTargetIdsVotedBetween(
                appliedBefore.minus(RECALCULATION_WINDOW), appliedBefore);

        for (Long targetId : targetIds) {
            MannerVoteCount count = mannerscoreVoteRepository.countRecentVotes(targetId, appliedBefore, MAX_APPLIED_VOTES);

            // 회원가입 때 만들어지지만, 그 전에 가입한 회원은 행이 없을 수 있어 새로 만든다
            Mannerscore mannerscore = mannerscoreRepository.findByMemberId(targetId)
                    .orElseGet(() -> Mannerscore.createDefault(memberRepository.getReferenceById(targetId)));
            mannerscore.applyVotes((int) count.getLikeCount(), (int) count.getDislikeCount());
            mannerscoreRepository.save(mannerscore);
        }
        return targetIds.size();
    }
}
