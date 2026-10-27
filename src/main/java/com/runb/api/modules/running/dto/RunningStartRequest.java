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

        // 모임 출발지 (프론트가 화면에 보여 주는 좌표)
        // TODO: 모임 좌표 컬럼(Tarantoss) 생기면 DB에서 읽고 요청 필드 제거
        @NotNull(message = "출발지 위도를 입력해 주세요.")
        @DecimalMin(value = "-90.0", message = "출발지 위도는 -90 ~ 90 사이여야 합니다.")
        @DecimalMax(value = "90.0", message = "출발지 위도는 -90 ~ 90 사이여야 합니다.")
        Double startLatitude,

        @NotNull(message = "출발지 경도를 입력해 주세요.")
        @DecimalMin(value = "-180.0", message = "출발지 경도는 -180 ~ 180 사이여야 합니다.")
        @DecimalMax(value = "180.0", message = "출발지 경도는 -180 ~ 180 사이여야 합니다.")
        Double startLongitude
) {
}
