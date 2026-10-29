package com.runb.api.modules.course.dto;

import com.runb.api.global.dto.CoordinateResponse;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.course.entity.CourseType;
import com.runb.api.modules.tag.dto.TagItemResponse;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

/**
 * 코스 상세 조회(GET /api/courses/{courseId}) 응답 = 웹이 받는 JSON 모양
 * 명세 3.3: 경로·출발/도착 지점·총거리, 태그 4분류, 완주·좋아요·후기 수
 * 최신 후기 3개는 여기에 넣지 않음: 후기 목록 API(GET /api/reviews?courseId=&size=3)가 이미 있어서
 *   프론트가 그 API로 따로 불러옴
 */
public record CourseDetailResponse(
        Long courseId,                      // 코스 번호
        String courseName,                  // 코스 이름
        String description,                 // 코스 설명 (없으면 null)
        String photoUrl,                    // 코스 등록 때 사용자가 올린 사진 주소 (없으면 null)
        String courseThumbnail,             // 썸네일 주소 (목록 API 와 같은 이름)
        CourseType courseType,              // ONE_WAY(편도) / LOOP(순환)
        String locationName,                // 대표 자치구 이름 (예: 마포구)
        Integer distanceM,                  // 총 거리(m) (목록 API 와 같은 이름)
        CoordinateResponse startPoint,      // 출발 지점 { latitude, longitude }
        CoordinateResponse endPoint,        // 도착 지점 { latitude, longitude }
        List<CoordinateResponse> path,      // 전체 경로 (GPS 좌표 순서 그대로, 카카오맵에 선으로 그릴 때 사용)
        Integer completionCount,            // 누적 완주 수
        Integer likeCount,                  // 좋아요 수
        Integer reviewCount,                // 후기 수
        List<TagItemResponse> tags,         // 카테고리별 대표 태그 (선택된 태그가 없는 카테고리는 빠짐)
        boolean liked,                      // 내가 좋아요를 눌렀는지 (로그인 안 했으면 false)
        OffsetDateTime createdAt            // 코스 등록 일시 (서울 시간 +09:00)
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /**
     * 코스 + 자치구 이름 + 대표 태그 + 좋아요 상태 -> 웹에 보낼 응답 모양으로 바꿈
     * 1. 경로: DB 선 도형 -> 위도·경도 목록 (순서 그대로)
     * 2. 등록 일시: 서울 시간(+09:00)으로 맞춤
     * 3. 출발·도착 지점: DB 점 도형 -> 위도·경도
     * 4. 나머지는 그대로 옮겨 담음
     */
    public static CourseDetailResponse of(Course course, String locationName, List<TagItemResponse> tags, boolean liked) {
        // 1. 경로: DB의 선 도형(LineString)을 웹이 읽을 수 있는 위도·경도 목록으로 바꿈
        //    도형은 자바 객체라 그대로 JSON 으로 보낼 수 없고, 숫자도 (경도, 위도) 순서라 웹이 쓰기 어려움
        //    getCoordinates(): 선에서 점들을 순서대로 꺼냄 (예: (x=126.895, y=37.556), ...)
        //    map(...): 점마다 CoordinateResponse(위도, 경도)로 바꿈 -> Y가 위도, X가 경도 (반대로 넣으면 엉뚱한 곳에 찍힘)
        //    toList(): 순서 그대로 목록으로 모음 -> 웹이 이 순서대로 이어서 카카오맵에 선을 그림
        List<CoordinateResponse> path = Arrays.stream(course.getPath().getCoordinates())
                .map(coordinate -> new CoordinateResponse(coordinate.getY(), coordinate.getX()))
                .toList();

        // 2. 등록 일시: DB 시각을 같은 순간의 서울 시간(+09:00)으로 바꿈 (비어 있으면 null 그대로)
        OffsetDateTime createdAt = course.getCreatedAt() == null
                ? null
                : course.getCreatedAt().atZoneSameInstant(SEOUL).toOffsetDateTime();

        return new CourseDetailResponse(
                course.getId(),
                course.getName(),
                course.getDescription(),
                course.getPhotoUrl(),
                course.getThumbnailUrl(),
                course.getCourseType(),
                locationName,
                course.getDistanceMeters(),
                CoordinateResponse.from(course.getStartPoint()),  // 3. 출발 지점 점 도형 -> 위도·경도
                CoordinateResponse.from(course.getEndPoint()),    // 3. 도착 지점 점 도형 -> 위도·경도
                path,
                course.getCompletionCount(),
                course.getLikeCount(),
                course.getReviewCount(),
                tags,
                liked,
                createdAt
        );
    }
}