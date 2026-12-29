package com.runb.api.modules.inquiry.dto;

import com.runb.api.modules.inquiry.entity.Inquiry;
import com.runb.api.modules.inquiry.entity.InquiryStatus;

import java.time.OffsetDateTime;

public record InquiryDetailResponse(
        Long inquiryId,
        String title,
        String content,
        InquiryStatus status,
        String answer,              // 답변 전이면 null
        OffsetDateTime answeredAt,  // 답변 전이면 null
        OffsetDateTime createdAt
) {
    public static InquiryDetailResponse from(Inquiry inquiry) {
        return new InquiryDetailResponse(
                inquiry.getId(),
                inquiry.getTitle(),
                inquiry.getContent(),
                inquiry.getStatus(),
                inquiry.getAnswer(),
                inquiry.getAnsweredAt(),
                inquiry.getCreatedAt()
        );
    }
}
