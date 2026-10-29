package com.runb.api.modules.notice.dto;

import com.runb.api.modules.notice.entity.Notice;

import java.time.OffsetDateTime;

public record NoticeDetailResponse(
        Long noticeId,
        String title,
        String content,
        OffsetDateTime createdAt
) {
    public static NoticeDetailResponse from(Notice notice) {
        return new NoticeDetailResponse(
                notice.getId(),
                notice.getTitle(),
                notice.getContent(),
                notice.getCreatedAt()
        );
    }
}
