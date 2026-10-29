package com.runb.api.modules.course.dto;

import java.util.List;

/**
 * 보행자 경로 응답
 * coordinates: 경로 좌표를 순서대로. 첫 좌표 = 도로 위로 보정된 출발점, 마지막 좌표 = 도로 위로 보정된 도착점
 * distanceKm: 경로 거리(km)
 * 예: { "coordinates": [ { "lat": 37.52841, "lng": 126.93262 }, ... ], "distanceKm": 0.42 }
 */
public record WalkingRouteResponse(
        List<RoutePoint> coordinates,
        double distanceKm
) {}
