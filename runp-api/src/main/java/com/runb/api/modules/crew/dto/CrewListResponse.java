package com.runb.api.modules.crew.dto;

import java.util.List;
import org.springframework.data.domain.Page;

public record CrewListResponse(
        List<CrewSummaryResponse> crews,   // 모임 목록 (내가 참가 중인 모임은 빠짐)
        List<CrewSummaryResponse> myCrews, // 내가 참가 중인 모임 (출발 + 4시간 전까지, 출발 빠른 순). 첫 페이지에만 있고, 다음 페이지·비로그인은 빈 목록
        int page,                          // 현재 페이지 번호 (0부터)
        int size,                          // 한 페이지당 개수
        long totalElements,                // 조건에 맞는 전체 모임 수 (myCrews 제외)
        boolean hasNext                    // 다음 페이지가 있는지
) {

    public static CrewListResponse from(Page<CrewSummaryResponse> page, List<CrewSummaryResponse> myCrews) {
        return new CrewListResponse(
                page.getContent(),
                myCrews,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.hasNext()
        );
    }
}
