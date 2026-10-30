package com.runb.api.modules.crew.dto;

import org.springframework.data.domain.Sort;

/**
 * 모임 목록 조회(GET /api/crews/crewsList)의 정렬 기준 (sort 파라미터 값)
 * 정의되지 않은 값이 오면 스프링이 enum으로 못 바꿔서 자동으로 400 처리
 * 출발 일시가 같은 모임끼리는 crew_id 오름차순(먼저 개설된 순)으로 한 번 더 정렬해서 페이지가 흔들리지 않게 한다
 */
public enum CrewSort {

    START_ASC(Sort.Direction.ASC),   // 출발 일시 빠른 순 (기본)
    START_DESC(Sort.Direction.DESC), // 출발 일시 늦은 순
    DISTANCE(null);                  // 내 위치에서 모임 출발지가 가까운 순 (latitude·longitude 필요, 정렬은 쿼리에 직접 적음)

    private final Sort.Direction direction;

    CrewSort(Sort.Direction direction) {
        this.direction = direction;
    }

    /**
     * 출발 일시순 정렬 -> 스프링 Sort. 거리순은 계산한 거리로 정렬해야 해서 Sort 로 표현하지 않는다 (CrewRepository.searchCrewsByDistance)
     */
    public Sort toSort() {
        if (this == DISTANCE) {
            return Sort.unsorted();
        }
        return Sort.by(direction, "startAt").and(Sort.by(Sort.Direction.ASC, "id"));
    }
}
