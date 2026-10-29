package com.runb.api.modules.inquiry.dto;

import com.runb.api.modules.inquiry.entity.Inquiry;
import com.runb.api.modules.inquiry.entity.InquiryStatus;

import java.time.OffsetDateTime;

// 나의 민원 목록의 한 줄
public record InquirySummaryResponse(
        Long inquiryId,
        String title,
        InquiryStatus status,
        OffsetDateTime createdAt
) {
    public static InquirySummaryResponse from(Inquiry inquiry) {
        return new InquirySummaryResponse(
                inquiry.getId(),
                inquiry.getTitle(),
                inquiry.getStatus(),
                inquiry.getCreatedAt()
        );
    }
}
