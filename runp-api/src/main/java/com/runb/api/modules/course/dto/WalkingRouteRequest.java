package com.runb.api.modules.course.dto;

/**
 * 보행자 경로 요청: 두 지점 사이의 경로를 달라는 요청
 * 예: { "from": { "lat": 37.5284, "lng": 126.9326 }, "to": { "lat": 37.5300, "lng": 126.9290 } }
 *
 * @Valid 로 검사하면 400 message 가 "Bad Request - ..." 로 내려가서,
 * 프론트가 분기하는 INVALID_ROUTE_REQUEST 를 그대로 내려주려고 WalkingRouteService 에서 직접 검사한다.
 */
public record WalkingRouteRequest(
        RoutePoint from,  // 출발 지점
        RoutePoint to     // 도착 지점
) {
    public boolean isValid() {
        return from != null && from.isValid() && to != null && to.isValid();
    }
}
