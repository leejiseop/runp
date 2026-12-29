package com.runb.api.modules.course.repository;

/**
 * 코스 태그 집계 쿼리(CourseTagRepository.countTagsByCourseId)의 결과 한 줄 = 태그 하나와 골라진 횟수
 * 예: { tagId: 12, name: "언덕", category: "TERRAIN", selectedCount: 2 }
 *
 * 네이티브 SQL 은 DB에 그대로 보내는 말이라 자바 상자(record)를 만들라고 시킬 수 없음 (DB는 칸 이름·값이 적힌 표만 돌려줌)
 * -> 그래서 interface 로 만들고, 스프링이 표의 칸 이름(AS "tagId")과 같은 메서드(getTagId)에 값을 채워 줌
 * -> 쿼리의 AS 이름과 아래 메서드 이름("get" 뒤)이 꼭 같아야 함 (다르면 null)
 */
public interface CourseTagCount {

    // 태그 번호 (예: 12)
    Long getTagId();

    // 태그 이름 (예: 언덕)
    String getName();

    // 태그 카테고리 (TERRAIN / SURFACE / RESTROOM / ETC), DB에서 글자로 옴
    String getCategory();

    // 이 태그가 모두 몇 번 골라졌는지 (코스 만들 때 + 후기에서 고른 횟수, 예: 언덕 2)
    // 지금은 안 씀: DB가 이미 많이 골라진 순서로 줄 세워 주고, 자바는 먼저 온 순서만 보고 고르기 때문
    Long getSelectedCount();
}
