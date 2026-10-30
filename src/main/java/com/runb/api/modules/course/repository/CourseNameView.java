package com.runb.api.modules.course.repository;

/**
 * 코스 ID와 이름만 담는 조회 결과 (CourseRepository.findNamesByIdIn)
 * 코스 엔티티를 통째로 읽으면 경로(path, 좌표 최대 2000개)까지 읽어서, 이름만 필요할 때는 이 두 칸만 가져온다.
 * 특정 화면의 응답 모양과 묶이지 않도록 Repository 쪽에 둔다 — 쓰는 쪽(Service)이 필요한 응답으로 바꾼다.
 */
public interface CourseNameView {

    Long getId();

    String getName();
}
