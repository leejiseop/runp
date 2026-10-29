package com.runb.api.modules.notice.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record NoticeListResponse(
        List<NoticeSummaryResponse> notices,    // 공지사항 목록 (최신순)
        int page,                               // 현재 페이지 번호 (0부터)
        int size,                               // 한 페이지당 개수
        long totalElements,                     // 전체 개수
        int totalPages                          // 전체 페이지 수
) {
    public static NoticeListResponse from(Page<NoticeSummaryResponse> page) {
        return new NoticeListResponse(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
