package com.runb.api.modules.crew.dto;

/**
 * 모임 목록 카드의 모집 상태
 */
public enum RecruitmentStatus {

    RECRUITING, // 모집 중 (현재 인원 < 최대 인원)
    FULL;       // 정원 마감 (현재 인원 >= 최대 인원)

    public static RecruitmentStatus of(long currentParticipants, int maxParticipants) {
        return currentParticipants >= maxParticipants ? FULL : RECRUITING;
    }
}
