package com.runb.api.modules.location.repository;

import com.runb.api.modules.location.dto.LocationResponse;
import com.runb.api.modules.location.entity.Location;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * 전체 실행 흐름
 * 1. 프론트가 경로를 보냄
 * Service가 경로 -> 선(LineString)으로 바꿈(GeometryUtils)
 * 선 -> 글자(WKT)로 바꿈: "LINESTRING (126.97 37.51, 126.99 37.51...)"
 * locationRepository.findTop2ByPathOrderByOverlapDesc(글자) 호출 <- 이 파일
 * DB가 SQL 실행 -> 구 목록(최대 2개) 돌려줌
 * Service가 첫 번째를 location(대표 구), 두 번째를 location2에 넣어 코스 저장
*/
@Repository
public interface LocationRepository extends JpaRepository<Location, Long> {

    /**
     * 경로가 지나는 자치구를 최대 2개 찾음
     * - ST_Intersects: 구 경계(boundary)와 경로가 조금이라도 겹치는 구만 고름
     * - ST_Intersection + ST_Length: 그 구 안을 지나간 경로 길이를 재서
     * - ORDER BY ... DESC: 많이 지나간 구가 앞에 오게 정렬함 -> 첫 번째가 대표 자치구
     * - LIMIT 2: Course에 저장 칸이 2개(location, location2)뿐이라 2개까지만
     * - deleted_at IS NULL: 삭제 처리된 구는 제외
     */
    @Query(value = """
            SELECT l.*
            FROM location l
            WHERE l.deleted_at IS NULL AND ST_Intersects(l.boundary, ST_GeomFromText(:pathWkt, 4326))
            ORDER BY ST_Length(ST_Intersection(l.boundary, ST_GeomFromText(:pathWkt, 4326))) DESC
            LIMIT 2
            """, nativeQuery = true)
    List<Location> findTop2ByPathOrderByOverlapDesc(@Param("pathWkt") String pathWkt);

    /**
     * 자치구 목록 조회 (GET /api/locations)
     * - 삭제되지 않은 구(deleted_at IS NULL)만
     * - 이름 가나다순 정렬(ORDER BY name)
     * - SELECT new ...LocationResponse(code, name): 응답에 필요한 코드와 이름만 고름
     *   Location 엔티티를 통째로 가져오면 자치구 경계(25개 구 합쳐 좌표 약 5만 개)까지 읽기 때문
     */
    @Query("""
            SELECT new com.runb.api.modules.location.dto.LocationResponse(l.code, l.name)
            FROM Location l
            WHERE l.deletedAt IS NULL
            ORDER BY l.name
            """)
    List<LocationResponse> findAllLocationResponses();

    /**
     * 자치구 이름만 꺼냄 (코스 상세 조회용)
     * Location 엔티티를 통째로 꺼내면 자치구 경계(boundary)까지 읽어서, 이름 칸만 고름
     */
    @Query("SELECT l.name FROM Location l WHERE l.id = :locationId")
    String findNameById(@Param("locationId") Long locationId);
}
