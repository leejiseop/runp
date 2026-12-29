package com.runb.api.modules.course.dto;

import com.runb.api.global.dto.CoordinateRequest;
import com.runb.api.modules.course.entity.CourseType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.OffsetDateTime;

/**
 * 트랙 등록(POST /api/gps/courses) 요청 양식의 Body와 맞춤
 * 프론트가 코스 등록해주세요! 라고 보낼 때 채워야 하는 주문서 양식
 * 칸이 비었거나 글자 수가 넘치는 등, 이 곳의 검사 표시에 안 맞으면 컨트롤러에 들어오기 전에 400으로 거절됨
 */
public record CourseCreateRequest(

        // 코스명: 필수, 1-30자 (중복 허용)
        @NotBlank(message = "코스명은 필수입니다.")
        @Size(max = 30, message = "코스명은 30자 이하여야 합니다.")
        String courseName,

        // 코스 설명: 선택, 최대 100자
        @Size(max = 100, message = "코스 설명은 100자 이하여야 합니다.")
        String description,

        // 코스 사진 1장: 선택, S3에 먼저 올리고 받은 키 (예: course/abc.jpg)
        String photoKey,

        // 코스 유형: 필수, ONE_WAY(편도) 또는 LOOP(순환)
        // 다른 값이 오면 스프링이 enum으로 못 바꿔서 자동으로 400 처리
        @NotNull(message = "코스 유형은 필수입니다.")
        CourseType courseType,

        // 코스 거리(m): 필수, 1000이상
        // 1km 미만이면 명세의 에러코드를 메시지로 돌려줌
        @NotNull(message = "코스 거리는 필수입니다.")
        @Min(value = 1000, message = "COURSE_DISTANCE_TOO_SHORT")
        Integer distanceM,

        // 경로 좌표 목록: 필수, 2-2000개 시간 순
        // @Valid: 목록 안의 좌표 하나하나에도 CoordinateRequest의 범위 검사를 적용하라는 뜻
        @NotNull(message = "경로는 필수입니다.")
        @Size(min = 2, max = 2000, message = "경로 좌표는 2개 이상 2000개 이하여야 합니다.")
        List<@Valid @NotNull CoordinateRequest> path,

        // 태그 3종: 모두 선택, 카테고리당 최대 1개 라서 ID 하나씩만 받음
        Long terrainTagId,  // 지형
        Long surfaceTagId,  // 노면
        Long restroomTagId, // 화장실

        // 기타 태그: 선택, 사용자가 직접 입력, 10자 이내
        @Size(max = 10, message = "기타 태그는 10자 이하여야 합니다.")
        String etcTag,

        // 코스 썸네일: 필수, 프론트가 경로로 그린 이미지를 S3에 올리고 받은 키 (예: course/thumb/abc.png)
        @NotBlank(message = "썸네일은 필수입니다.")
        String thumbnailKey,

        // 러닝 시작 시각: 필수. 예: "2026-10-23T06:30:00+09:00"
        // OffsetDateTime = 날짜·시각 + 시간대(+09:00)까지 담는 타입. DB 컬럼(timestamptz)과 같은 종류
        @NotNull(message = "시작 시각은 필수입니다.")
        OffsetDateTime startedAt,

        // 러닝 종료 시각: 필수
        @NotNull(message = "종료 시각은 필수입니다.")
        OffsetDateTime endedAt,

        // 일시정지를 뺀 실제 운동 시간(초): 필수, 0 이상
        @NotNull(message = "운동 시간은 필수입니다.")
        @PositiveOrZero(message = "운동 시간은 0 이상이어야 합니다.")
        Integer elapsedSec
) implements CourseFormRequest {
}
