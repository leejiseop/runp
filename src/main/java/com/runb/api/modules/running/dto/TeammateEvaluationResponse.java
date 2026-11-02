package com.runb.api.modules.running.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.runb.api.modules.mannerscore.dto.MannerEvaluation;
import java.time.LocalDateTime;

/**
 * 팀원 평가 성공(201) 응답. 매너 평가 서비스 응답에서 회원 ID(targetParticipantId)는 빼고 targetKey 로 돌려준다
 *
 * @param targetKey       평가한 팀원의 익명 키 (요청 경로 그대로)
 * @param evaluation      남긴 평가 (LIKE | DISLIKE)
 * @param nextEvaluableAt 같은 상대를 다시 평가할 수 있는 시각 (한국 시간)
 */
public record TeammateEvaluationResponse(
        String targetKey,
        MannerEvaluation evaluation,
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime nextEvaluableAt
) {
}
