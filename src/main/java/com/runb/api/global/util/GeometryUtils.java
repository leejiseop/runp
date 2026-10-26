package com.runb.api.global.util;

import com.runb.api.global.dto.CoordinateRequest;   // 좌표 상자 하나
import java.util.List;
import org.locationtech.jts.geom.Coordinate;    // JTS(지도 도형 라이브러리)에서 쓰는 좌표 한 개
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;    // 선(경로)
import org.locationtech.jts.geom.Point;     // 점
import org.locationtech.jts.geom.PrecisionModel;    // 좌표를 소수점 몇 자리까지 쓸 지 정하는 규칙

/**
 * 위도·경도 숫자를 DB(PostGIS)가 이해하는 지도 도형으로 바꿔 주는 도구.
 * - 좌표 1개  → Point (지도에 꽂은 압정)
 * - 좌표 목록 → LineString (압정들을 순서대로 실로 이은 선)
 */
public final class GeometryUtils {

    // 4326 = "이 숫자는 GPS 위도/경도(WGS84)"라는 꼬리표
    // DB 컬럼도 geometry(...., 4326)으로 되어 있어서 반드시 같은 값이어야 함
    private static final int SRID_WGS84 = 4326;

    // 도형 (점, 선)을 만들어주는 공장. 모든 도형에 4326 꼬리표를 붙여서 만듦
    private static final GeometryFactory GEOMETRY_FACTORY = new GeometryFactory(new PrecisionModel(), SRID_WGS84);

    // 도구 모음 클래스라 객체를 만들 필요가 없어서 생성자를 막아둠
    private GeometryUtils() {}

    /**
     * 좌표 1개 → 압정(Point).
     * 코스의 출발점(startPoint), 도착점(endPoint)을 만들 때 쓴다.
     */
    public static Point toPoint(CoordinateRequest coordinate) {
        // CoordinateRequest를 JTS좌표(Coordinate)로 바꿈
        // 그리고 그 좌표로 점을 만듦
        return GEOMETRY_FACTORY.createPoint(toCoordinate(coordinate));
    }

    /**
     * 좌표 목록 → 선(LineString).
     * 받은 순서 그대로 이어서 코스 경로(path)를 만든다.
     */
    public static LineString toLineString(List<CoordinateRequest> path) {
        Coordinate[] coordinates = path.stream()
                .map(GeometryUtils::toCoordinate)   // 좌표 하나하나를 도형용 좌표로 바꾸고
                .toArray(Coordinate[]::new);    // 배열로 모아서
        return GEOMETRY_FACTORY.createLineString(coordinates);  // 선으로 잇기
    }

    /**
     * 도형 세계는 (가로 x, 세로 y) = (경도, 위도) 순서
     * 평소 말하는 "위도, 경도"와 반대라서, 순서를 바꾸면 서울이 엉뚱한 곳에 찍힘
     */
    private static Coordinate toCoordinate(CoordinateRequest coordinate) {
        return new Coordinate(coordinate.longitude(), coordinate.latitude());
    }

}
