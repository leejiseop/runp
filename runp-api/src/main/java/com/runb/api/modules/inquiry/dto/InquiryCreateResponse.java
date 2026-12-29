package com.runb.api.modules.inquiry.dto;

import com.runb.api.modules.inquiry.entity.Inquiry;
import com.runb.api.modules.inquiry.entity.InquiryStatus;

import java.time.OffsetDateTime;

public record InquiryCreateResponse(
        Long inquiryId,
        InquiryStatus status,       // 작성 직후는 PENDING
        OffsetDateTime createdAt
) {
    public static InquiryCreateResponse from(Inquiry inquiry) {
        return new InquiryCreateResponse(inquiry.getId(), inquiry.getStatus(), inquiry.getCreatedAt());
    }
}
