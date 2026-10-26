package com.runb.api.global.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/**
 * 코스 등록, GPS 업로드 등 경로를 받는 모든 API에서 같이 사용
 * 프론트가 보낸 좌표 한 개({ "latitude": ..., "longitude": ... })를 담는 객체.
 * 비어 있거나 지구 범위를 벗어난 값은 걸러 내고,
 * 다른 코드에서 latitude(), longitude()로 꺼내 쓸 수 있게 한다.
 * 예: { "latitude": 37.5101, "longitude": 126.9958 }
 */
public record CoordinateRequest(

    // 위도(남북 위치). 지구에서 가능한 범위는 -90 ~ 90
    @NotNull
    @DecimalMin("-90.0")
    @DecimalMax("90.0")
    Double latitude,

    // 경도(동서 위치). 지구에서 가능한 범위는 -180 ~ 180
    @NotNull
    @DecimalMin("-180.0")
    @DecimalMax("180.0")
    Double longitude
){}
