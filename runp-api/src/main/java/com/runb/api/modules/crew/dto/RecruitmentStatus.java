package com.runb.api.modules.crew.dto;

import java.time.OffsetDateTime;

/**
 * 모임 목록 카드의 모집 상태
 * 화면에서는 FULL·CLOSED 모두 "마감" 배지로 보이지만, 내가 참가 중일 때 취소할 수 있는지(FULL 은 가능, CLOSED 는 불가)가 달라 구분한다
 */
public enum RecruitmentStatus {

    RECRUITING, // 모집 중 (현재 인원 < 최대 인원)
    FULL,       // 정원 마감 (현재 인원 >= 최대 인원). 누가 나가면 다시 RECRUITING
    CLOSED;     // 참가 확정 시간(출발 confirmMinute 분 전)이 지나 모집 종료. 참가·참가 취소 모두 불가

    public static RecruitmentStatus of(long currentParticipants, int maxParticipants) {
        return currentParticipants >= maxParticipants ? FULL : RECRUITING;
    }

    // 모임 목록용: 참가 확정 시간이 지났으면 인원과 상관없이 CLOSED
    public static RecruitmentStatus of(long currentParticipants, int maxParticipants,
                                       OffsetDateTime confirmDeadline, OffsetDateTime now) {
        if (!now.isBefore(confirmDeadline)) {
            return CLOSED;
        }
        return of(currentParticipants, maxParticipants);
    }
}
