package com.runb.api.modules.location.dto;

/**
 * 자치구 목록 조회(GET /api/locations) 응답의 구 한 개
 * 프론트엔드에는 자치구 코드와 이름만 전달 (경계 좌표 같은 큰 값은 보내지 않음)
 * record는 데이터를 저장하는 객체를 간단하게 만드는 자바 문법
 * LocationRepository.findAllLocationResponses가 DB에서 코드와 이름만 골라서 바로 이 상자로 만들어 줌
 */
public record LocationResponse(
        String locationCode,    // 행정표준코드 (시군구 5자리, 예: 11680)
        String locationName     // 자치구 이름 (예: 강남구)
) {
}