package com.runb.api.modules.inquiry.controller;

import com.runb.api.modules.inquiry.dto.InquiryDetailResponse;
import com.runb.api.modules.inquiry.dto.InquiryListResponse;
import com.runb.api.modules.inquiry.service.InquiryService;
import com.runb.api.response.DataResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 나의 민원 API (access token 필요)
 * 대상 회원은 경로가 아니라 토큰의 회원 id 로 정한다.
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members/me/inquiries")
public class MemberInquiryController {

    private final InquiryService inquiryService;

    /**
     * 나의 민원 목록 조회 (최신순)
     * 요청: GET /api/members/me/inquiries?page=0&size=10
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": InquiryListResponse }
     * - 400: page 가 음수이거나 size 가 1~50 범위 밖
     */
    @GetMapping
    public DataResponse<InquiryListResponse> getMyInquiries(
            @AuthenticationPrincipal Long memberId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return DataResponse.of(inquiryService.getMyInquiries(memberId, page, size));
    }

    /**
     * 나의 민원 상세 조회
     * 요청: GET /api/members/me/inquiries/{inquiryId}
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": InquiryDetailResponse }
     * - 403: 본인이 작성한 민원이 아님
     * - 404: 존재하지 않는 민원
     */
    @GetMapping("/{inquiryId}")
    public DataResponse<InquiryDetailResponse> getMyInquiry(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long inquiryId
    ) {
        return DataResponse.of(inquiryService.getMyInquiry(memberId, inquiryId));
    }
}
