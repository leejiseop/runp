package com.runb.api.modules.running.dto;

import com.runb.api.modules.mannerscore.dto.MannerEvaluation;
import jakarta.validation.constraints.NotNull;

/**
 * 팀원 평가 요청 (POST /api/crews/{crewId}/running-records/teammates/{targetKey}/evaluation)
 * LIKE / DISLIKE 외의 값이 오면 JSON 변환 단계에서 400 이 된다
 */
public record TeammateEvaluationRequest(
        @NotNull(message = "평가 값은 필수입니다.")
        MannerEvaluation evaluation
) {
}
