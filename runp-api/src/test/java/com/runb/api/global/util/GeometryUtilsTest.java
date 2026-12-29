package com.runb.api.global.util;

import static org.assertj.core.api.Assertions.assertThat;   // 이 값이 ~인지 확인해 라는 검사 도구

import com.runb.api.global.dto.CoordinateRequest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Point;

import javax.sound.sampled.Line;

/**
 * GeometryUtils가 좌표를 올바르게 바꾸는지 확인한다.
 * DB 없이 자바 코드만으로 돌아가는 테스트라 바로 실행할 수 있다.
 */
class GeometryUtilsTest {

    /**
     * given: 주어졌을 때
     * when: 이걸 하면
     * then: 이렇게 돼야 함
     */
    @Test
    void 좌표는_경도_위도_순서로_변환된다() { // 결과 창에 이 이름이 그대로 떠서 무엇을 확인했는지 바로 보이게 하기 위해 한글 사용
        // given: 반포한강공원 근처 좌표 (위도 37.5101, 경도 126.9958)
        CoordinateRequest coordinate = new CoordinateRequest(37.5101, 126.9958);

        // when: 점(Point)로 바꾸면
        Point point = GeometryUtils.toPoint(coordinate);

        // then: 가로(x)에는 경도, 세로(y)에는 위도가 들어가야 함
        assertThat(point.getX()).isEqualTo(126.9958);
        assertThat(point.getY()).isEqualTo(37.5101);
        assertThat(point.getSRID()).isEqualTo(4326);
    }

    @Test
    void 경로는_순서를_유지한_선으로_변환된다() {
        // given: 좌표 2개짜리 경로
        List<CoordinateRequest> path = List.of(
                new CoordinateRequest(37.5101, 126.9958),
                new CoordinateRequest(37.5125, 126.9975));

        // when: 선(LineString)으로 바꾸면
        LineString line = GeometryUtils.toLineString(path);

        // then: 점 2개가 들어간 순서 그대로 이어져 있어야 함
        assertThat(line.getNumPoints()).isEqualTo(2);
        assertThat(line.getStartPoint().getX()).isEqualTo(126.9958);    // 첫 점 = 출발점
        assertThat(line.getEndPoint().getX()).isEqualTo(126.9975);      // 끝 점 = 도착점
        assertThat(line.getSRID()).isEqualTo(4326);
    }
}