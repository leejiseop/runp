package com.runb.api.modules.running.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record RunningFinishRequest(
        // 내 현재 위치
        @NotNull(message = "위도를 입력해 주세요.")
        @DecimalMin(value = "-90.0", message = "위도는 -90 ~ 90 사이여야 합니다.")
        @DecimalMax(value = "90.0", message = "위도는 -90 ~ 90 사이여야 합니다.")
        Double latitude,

        @NotNull(message = "경도를 입력해 주세요.")
        @DecimalMin(value = "-180.0", message = "경도는 -180 ~ 180 사이여야 합니다.")
        @DecimalMax(value = "180.0", message = "경도는 -180 ~ 180 사이여야 합니다.")
        Double longitude,

        // 모임 도착지 (프론트가 화면에 보여 주는 좌표)
        // TODO: 모임 좌표 컬럼(Tarantoss) 생기면 DB에서 읽고 요청 필드 제거
        @NotNull(message = "도착지 위도를 입력해 주세요.")
        @DecimalMin(value = "-90.0", message = "도착지 위도는 -90 ~ 90 사이여야 합니다.")
        @DecimalMax(value = "90.0", message = "도착지 위도는 -90 ~ 90 사이여야 합니다.")
        Double endLatitude,

        @NotNull(message = "도착지 경도를 입력해 주세요.")
        @DecimalMin(value = "-180.0", message = "도착지 경도는 -180 ~ 180 사이여야 합니다.")
        @DecimalMax(value = "180.0", message = "도착지 경도는 -180 ~ 180 사이여야 합니다.")
        Double endLongitude,

        // 일시정지 구간을 뺀 운동 시간 (프론트 계산)
        @NotNull(message = "운동 시간을 입력해 주세요.")
        @Positive(message = "운동 시간은 0보다 커야 합니다.")
        Integer elapsedSeconds,

        // 일시정지 구간을 뺀 이동 거리 (프론트 계산)
        @NotNull(message = "이동 거리를 입력해 주세요.")
        @PositiveOrZero(message = "이동 거리는 0 이상이어야 합니다.")
        Integer distanceMeters
) {
}
