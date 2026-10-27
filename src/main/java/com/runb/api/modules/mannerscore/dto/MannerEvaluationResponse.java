package com.runb.api.modules.mannerscore.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;

/**
 * 매너 점수 평가 성공(201) 응답 양식
 */
public record MannerEvaluationResponse(
        Long crewId,                    // 모임 ID
        Long targetParticipantId,       // 평가한 참가자 ID

        // 같은 상대를 다시 평가할 수 있는 시각 (평가 시점 + 14일, 한국 시간). 예: 2026-11-04T18:30:00
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime nextEvaluableAt
) {
}
