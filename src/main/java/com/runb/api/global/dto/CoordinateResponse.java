package com.runb.api.global.dto;

import org.locationtech.jts.geom.Point;

/**
 * 응답으로 내려주는 좌표 한 개.
 * 예: { "latitude": 37.5101, "longitude": 126.9958 }
 * DB에 저장된 Point를 프론트가 읽기 쉬운 "위도, 경도" 숫자로 다시 바꿔줌
 * 코스를 등록하고 나면 응답에 출발 지점과 도착 지점을 돌려줘야 함
 * 그런데 DB에서 꺼낸 값은 Point라는 지도 전용 타입이라 프론트에 그대로 보내면 알아보기 어려우므로 다시 숫자 두개로 풀어 보내는 것
 */
public record CoordinateResponse(
        Double latitude,     // 위도
        Double longitude    // 경도
) {
    /**
     * Point → 위도·경도.
     * Point는 (x, y) = (경도, 위도) 순서라서 y가 위도, x가 경도다.
     * (GeometryUtils에서 넣을 때와 반대 방향으로 꺼내는 것)
     */
    public static CoordinateResponse from(Point point) { // 이 point로 상자를 만들어줘 라는 함수
        return new CoordinateResponse(point.getY(), point.getX());
    }
}
