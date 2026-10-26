package com.runb.api.modules.course.repository;

import com.runb.api.modules.course.entity.Course;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface CourseRepository extends JpaRepository<Course, Long> {

    /**
     * 경로의 실제 길이(m)를 DB(PostGIS)에게 계산시킨다.
     * - ST_GeomFromText(.., 4326): 글자를 지도 도형으로 바꿈 (4326 = GPS 좌표 꼬리표)
     * - CAST(.. AS geography): 지구가 둥근 걸 반영해서 "미터" 단위로 재라는 뜻
     *   (이게 없으면 위도·경도 숫자 차이로 재서 엉뚱한 값이 나온다)
     * - ST_Length: 선의 길이
     * @param pathWkt 경로를 글자로 적은 것. 예: "LINESTRING (126.9958 37.5101, 126.9975 37.5125)"
     *                SQL 안의 :pathWkt 자리에 들어간다
     * Wkt: Well-Known Text
     * @return 경로 길이(m)
     */
    @Query(value = """
            SELECT ST_Length(CAST(ST_GeomFromText(:pathWkt, 4326) AS geography))
            """, nativeQuery = true)
    Double calculateLengthMeters(@Param("pathWkt") String pathWkt);
}
