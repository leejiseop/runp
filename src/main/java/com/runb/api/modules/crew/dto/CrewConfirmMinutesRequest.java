package com.runb.api.modules.crew.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 참가확정시간 변경 요청 (방장)
 * 5분 단위는 Service 에서 검증한다 (모임 개설과 같은 규칙)
 *
 * @param confirmMinutes 바꿀 참가확정시간(분, 5분 단위·5~30분)
 */
public record CrewConfirmMinutesRequest(
        @NotNull(message = "참가확정시간을 입력해 주세요.")
        @Min(value = 5, message = "참가확정시간은 최소 5분입니다.")
        @Max(value = 30, message = "참가확정시간은 최대 30분입니다.")
        Integer confirmMinutes
) {
}
