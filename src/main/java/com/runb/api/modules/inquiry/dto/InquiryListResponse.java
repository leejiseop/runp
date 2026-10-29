package com.runb.api.modules.inquiry.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record InquiryListResponse(
        List<InquirySummaryResponse> inquiries, // 내가 작성한 민원 목록 (최신순)
        int page,                               // 현재 페이지 번호 (0부터)
        int size,                               // 한 페이지당 개수
        long totalElements,                     // 전체 개수
        int totalPages                          // 전체 페이지 수
) {
    public static InquiryListResponse from(Page<InquirySummaryResponse> page) {
        return new InquiryListResponse(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
