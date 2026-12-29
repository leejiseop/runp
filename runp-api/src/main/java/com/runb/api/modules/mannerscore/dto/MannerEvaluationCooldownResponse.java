package com.runb.api.modules.mannerscore.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;

/**
 * 2주 안에 이미 평가한 상대를 다시 평가했을 때(409) data 에 담는 양식
 */
public record MannerEvaluationCooldownResponse(

        // 같은 상대를 다시 평가할 수 있는 시각 (한국 시간). 예: 2026-11-04T18:30:00
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime nextEvaluableAt
) {
}
