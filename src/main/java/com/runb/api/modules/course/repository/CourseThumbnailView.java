package com.runb.api.modules.course.repository;

/**
 * 코스 ID·이름·썸네일만 담는 조회 결과 (CourseRepository.findThumbnailsByIdIn)
 * 코스 엔티티를 통째로 읽으면 경로(path, 좌표 최대 2000개)까지 읽어서, 카드에 필요한 세 칸만 가져온다.
 * CourseNameView 처럼 특정 화면의 응답 모양과 묶이지 않도록 Repository 쪽에 둔다 — 쓰는 쪽(Service)이 필요한 응답으로 바꾼다.
 */
public interface CourseThumbnailView {

    Long getId();

    String getName();

    String getThumbnailUrl();
}
