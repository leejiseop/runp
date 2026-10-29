package com.runb.api.modules.crew.dto;

import org.springframework.data.domain.Sort;

/**
 * 모임 목록 조회(GET /api/crews/crewsList)의 정렬 기준 (sort 파라미터 값)
 * 정의되지 않은 값이 오면 스프링이 enum으로 못 바꿔서 자동으로 400 처리
 * 출발 일시가 같은 모임끼리는 crew_id 오름차순(먼저 개설된 순)으로 한 번 더 정렬해서 페이지가 흔들리지 않게 한다
 */
public enum CrewSort {

    START_ASC(Sort.Direction.ASC),   // 출발 일시 빠른 순 (기본)
    START_DESC(Sort.Direction.DESC); // 출발 일시 늦은 순

    private final Sort.Direction direction;

    CrewSort(Sort.Direction direction) {
        this.direction = direction;
    }

    public Sort toSort() {
        return Sort.by(direction, "startAt").and(Sort.by(Sort.Direction.ASC, "id"));
    }
}
