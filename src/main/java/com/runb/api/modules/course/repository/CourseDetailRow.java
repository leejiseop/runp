package com.runb.api.modules.course.repository;

import com.runb.api.modules.course.entity.CourseType;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.LineString;

import java.time.OffsetDateTime;

/**
 * 코스 상세 조회 쿼리(CourseRepository.findDetailById)의 결과를 담는 상자
 * - DB에서 꺼낸 그대로 담음. 경로(path)·출발점·도착점은 아직 DB 도형(LineString, Point)이라 웹이 못 읽음
 *   -> CourseDetailResponse.of 에서 위도·경도 숫자로 바꾸고, 태그·좋아요 상태를 붙여 최종 응답을 만듦
 */

public record CourseDetailRow (
        Long courseId,
        String courseName,
        String description,
        String photoUrl, // // 코스 등록 때 사용자가 올린 사진 주소 (없으면 null)
        String thumbnailUrl,
        CourseType courseType, // ONE_WAY(편도) / LOOP(순환)
        String locationName,
        Integer distanceMeters,
        LineString path,
        Point startPoint,
        Point endPoint,
        Integer completionCount,
        Integer likeCount,
        Integer reviewCount,
        OffsetDateTime createdAt
) {

}
