package com.runb.api.modules.location.dto;

import java.util.List;

/**
 * 자치구 목록 조회(GET /api/locations) 응답
 * API 명세처럼 data 안에 "locations" 이름의 목록으로 내려가도록 한 번 감싼다
 * 예: { "locations": [ { "locationCode": "11680", "locationName": "강남구" }, ... ] }
 */
public record LocationListResponse(
        List<LocationResponse> locations
) {
}
