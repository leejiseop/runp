package com.runb.api.modules.running.dto;

import com.runb.api.global.dto.CoordinateRequest; // 좌표 한 개 {latitude, longitude} (GPS 코스 등록과 같은 DTO)
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;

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
        Integer distanceMeters,

        // 모임 러닝 중 뛴 경로 (프론트가 수집한 좌표, 시간 순서)
        // [쓰는 곳] RunningRecordService.finish -> CourseMatchService.isCompleted로 코스를 실제로 뛰었는지 판정
        // 최대 2000개: GPS 코스 등록과 같은 기준. 길게 뛰면 넘을 수 있어서 프론트가 20m 간격으로 정리해서 보냄
        @NotNull(message = "경로를 입력해주세요.")
        @Size(min = 2, max = 2000, message = "경로 좌표는 2개 이상 2000개 이하여야 합니다.")
        List<@Valid @NotNull CoordinateRequest> path
        // @Valid: 좌표 하나하나에도 위도/경도 범위 검사를 적용
) {
}