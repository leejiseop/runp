package com.runb.api.modules.inquiry.dto;

import com.runb.api.modules.inquiry.entity.Inquiry;
import com.runb.api.modules.inquiry.entity.InquiryStatus;

public record InquiryAnswerResponse(
        Long inquiryId,
        InquiryStatus status,   // 항상 ANSWERED
        String answer
) {
    public static InquiryAnswerResponse from(Inquiry inquiry) {
        return new InquiryAnswerResponse(inquiry.getId(), inquiry.getStatus(), inquiry.getAnswer());
    }
}
