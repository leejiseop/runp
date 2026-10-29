package com.runb.api.modules.notice.dto;

import com.runb.api.modules.notice.entity.Notice;

import java.time.OffsetDateTime;

// 공지 목록의 한 줄 (본문 제외)
public record NoticeSummaryResponse(
        Long noticeId,
        String title,
        OffsetDateTime createdAt
) {
    public static NoticeSummaryResponse from(Notice notice) {
        return new NoticeSummaryResponse(notice.getId(), notice.getTitle(), notice.getCreatedAt());
    }
}
