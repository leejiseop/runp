package com.runb.api.modules.mannerscore.dto;

import jakarta.validation.constraints.NotNull;

/**
 * 매너 점수 평가(POST /api/crews/{crewId}/manner-evaluations) 요청 양식
 * evaluation 에 LIKE / DISLIKE 외의 값이 오면 JSON 변환 단계에서 400 이 된다
 */
public record MannerEvaluationRequest(

        // 평가할 참가자의 회원 ID (crew_participant 는 모임 ID + 회원 ID 가 키)
        @NotNull(message = "평가할 참가자 ID는 필수입니다.")
        Long targetParticipantId,

        @NotNull(message = "평가 값은 필수입니다.")
        MannerEvaluation evaluation
) {
}
