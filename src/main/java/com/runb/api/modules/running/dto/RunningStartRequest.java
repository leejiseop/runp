package com.runb.api.modules.running.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record RunningStartRequest(
        // 내 현재 위치
        @NotNull(message = "위도를 입력해 주세요.")
        @DecimalMin(value = "-90.0", message = "위도는 -90 ~ 90 사이여야 합니다.")
        @DecimalMax(value = "90.0", message = "위도는 -90 ~ 90 사이여야 합니다.")
        Double latitude,

        @NotNull(message = "경도를 입력해 주세요.")
        @DecimalMin(value = "-180.0", message = "경도는 -180 ~ 180 사이여야 합니다.")
        @DecimalMax(value = "180.0", message = "경도는 -180 ~ 180 사이여야 합니다.")
        Double longitude,

        // [하위 호환] 예전에 프론트가 보내던 모임 출발지. 지금은 모임(crew.start_point)에서 읽으므로 받아도 무시한다
        // TODO: 프론트가 보내지 않게 되면 두 필드 삭제
        Double startLatitude,

        Double startLongitude
) {
}
