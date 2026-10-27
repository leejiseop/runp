package com.runb.api.global.util;

import org.locationtech.jts.geom.Point;

/**
 * 두 좌표 사이의 거리(m)를 하버사인 공식으로 계산한다.
 * 프론트도 하버사인으로 거리를 재기 때문에 같은 방식으로 맞춘다.
 */
public final class DistanceUtils {

    // 지구 평균 반지름 (m)
    private static final double EARTH_RADIUS_METERS = 6_371_008.8;

    private DistanceUtils() {}

    public static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /**
     * 좌표와 도형 점(Point) 사이의 거리.
     * Point는 (x, y) = (경도, 위도) 순서라서 꺼낼 때 순서를 바꾼다.
     */
    public static double haversineMeters(double latitude, double longitude, Point point) {
        return haversineMeters(latitude, longitude, point.getY(), point.getX());
    }
}
