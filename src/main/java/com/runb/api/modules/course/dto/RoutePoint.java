package com.runb.api.modules.course.dto;

/**
 * 보행자 경로 API(POST /api/courses/ors)에서 주고받는 좌표 한 개.
 * 프론트 지도 라이브러리와 같은 { lat, lng } 모양이라 CoordinateRequest(latitude, longitude)와 따로 둔다.
 * 예: { "lat": 37.5284, "lng": 126.9326 }
 */
public record RoutePoint(
        Double lat,  // 위도 (-90 ~ 90)
        Double lng   // 경도 (-180 ~ 180)
) {
    // 값이 비어 있지 않고 지구 범위 안인지
    public boolean isValid() {
        return lat != null && lng != null
                && lat >= -90 && lat <= 90
                && lng >= -180 && lng <= 180;
    }
}
