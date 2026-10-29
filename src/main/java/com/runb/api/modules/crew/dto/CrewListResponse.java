package com.runb.api.modules.crew.dto;

import java.util.List;
import org.springframework.data.domain.Page;

public record CrewListResponse(
        List<CrewSummaryResponse> crews, // 모임 목록
        int page,                        // 현재 페이지 번호 (0부터)
        int size,                        // 한 페이지당 개수
        long totalElements,              // 조건에 맞는 전체 모임 수
        boolean hasNext                  // 다음 페이지가 있는지
) {

    public static CrewListResponse from(Page<CrewSummaryResponse> page) {
        return new CrewListResponse(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.hasNext()
        );
    }
}
