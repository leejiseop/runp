package com.runb.api.modules.location.dto;


import com.runb.api.modules.location.entity.Location;

/**
 * DB에서 가져온 Location 객체를 프론트엔드에 보낼 DTO로 변환하는 클래스
 * Location에는 코드, 이름, 경계 좌표 등이 저장되어 있음
 * 프론트엔드에는 필요한 자치구 코드와 이름만 전달함
 * record는 데이터를 저장하는 객체를 간단하게 만드는 자바 문법
 * from()은 Location 객체를 받아 LocationResponse 객체로 변환하는 메서드
 * Service에서 map(LocationResponse::from)을 사용해 자치구 목록을 하나씩 변환함
 */

public record LocationResponse(
        String locationCode,
        String locationName
) {
    public static LocationResponse from(Location location) {
        return new LocationResponse(location.getCode(), location.getName());
    }
}
