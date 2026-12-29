package com.runb.api.global.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.runb.api.global.dto.CoordinateRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Point;

class DistanceUtilsTest {

    @Test
    @DisplayName("같은 좌표 사이의 거리는 0이다")
    void samePoint_isZero() {
        assertThat(DistanceUtils.haversineMeters(37.510, 127.100, 37.510, 127.100)).isZero();
    }

    @Test
    @DisplayName("위도 0.001도 차이는 약 111m다")
    void latitudeDifference() {
        double distance = DistanceUtils.haversineMeters(37.510, 127.100, 37.511, 127.100);

        assertThat(distance).isCloseTo(111.19, within(0.5));
    }

    @Test
    @DisplayName("경도 차이는 위도가 높을수록 짧아진다 (위도 37.5도에서 0.001도 = 약 88m)")
    void longitudeDifference() {
        double distance = DistanceUtils.haversineMeters(37.5, 127.100, 37.5, 127.101);

        assertThat(distance).isCloseTo(88.21, within(0.5));
    }

    @Test
    @DisplayName("출발점과 도착점을 바꿔도 거리는 같다")
    void symmetric() {
        double forward = DistanceUtils.haversineMeters(37.510, 127.100, 37.520, 127.110);
        double backward = DistanceUtils.haversineMeters(37.520, 127.110, 37.510, 127.100);

        assertThat(forward).isCloseTo(backward, within(1e-6));
    }

    @Test
    @DisplayName("Point와의 거리는 Point의 x를 경도, y를 위도로 읽는다")
    void point_readsLongitudeAsX() {
        Point start = GeometryUtils.toPoint(new CoordinateRequest(37.510, 127.100));

        double distance = DistanceUtils.haversineMeters(37.511, 127.100, start);

        assertThat(distance).isCloseTo(111.19, within(0.5));
    }
}
