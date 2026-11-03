package com.runb.api.modules.running.dto;

import java.time.OffsetDateTime;

/**
 * 내 진행 중 러닝 기록 (GET /api/members/me/running-records/active). 없으면 data 가 null
 * 화면이 기록 ID 를 잃었을 때(탭 닫힘 등) 이 기록을 정리(포기)하고 다시 시작할 수 있게 알려준다
 *
 * @param runningRecordId  포기 요청 경로에 넣는다
 * @param crewId           이 기록을 시작한 모임. 찾지 못하면 null
 * @param courseId         코스 ID
 * @param courseName       코스 이름
 * @param startedAt        시작 시각
 * @param finishDeadlineAt 마감 시각 (모임을 찾으면 약속 + 4시간, 못 찾으면 시작 + 4시간 5분 — 가장 늦은 경우)
 */
public record ActiveRunningRecordResponse(
        Long runningRecordId,
        Long crewId,
        Long courseId,
        String courseName,
        OffsetDateTime startedAt,
        OffsetDateTime finishDeadlineAt
) {
}
