package com.runb.api.modules.inquiry.controller;

import com.runb.api.modules.inquiry.dto.InquiryAnswerRequest;
import com.runb.api.modules.inquiry.dto.InquiryAnswerResponse;
import com.runb.api.modules.inquiry.service.InquiryService;
import com.runb.api.response.DataResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 민원 API (access token 필요. 관리자 여부는 Service 에서 AdminValidator 로 검사)
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/inquiries")
public class AdminInquiryController {

    private final InquiryService inquiryService;

    /**
     * 민원 답변 (이미 답변이 있으면 덮어쓴다. 같은 요청을 반복해도 결과가 같아 PUT)
     * 요청: PUT /api/admin/inquiries/{inquiryId}/answer (본문: { "answer": "..." })
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": InquiryAnswerResponse }
     * - 400: 답변이 비었거나 2000자 초과
     * - 403: 관리자 권한이 없음
     * - 404: 존재하지 않는 민원
     */
    @PutMapping("/{inquiryId}/answer")
    public DataResponse<InquiryAnswerResponse> answerInquiry(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long inquiryId,
            @Valid @RequestBody InquiryAnswerRequest request
    ) {
        return DataResponse.of(inquiryService.answerInquiry(memberId, inquiryId, request));
    }
}
