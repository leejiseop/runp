package com.runb.api.modules.inquiry.controller;

import com.runb.api.modules.inquiry.dto.InquiryCreateRequest;
import com.runb.api.modules.inquiry.dto.InquiryCreateResponse;
import com.runb.api.modules.inquiry.service.InquiryService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/inquiries")
public class InquiryController {

    private final InquiryService inquiryService;

    /**
     * 민원 작성 (로그인 필요)
     * 요청: POST /api/inquiries (본문: { "title": "...", "content": "..." })
     * 응답: HTTP 201 + { "code": 201, "message": "Created", "data": InquiryCreateResponse }
     * - 400: 제목·내용이 비었거나 길이 초과 (제목 50자, 내용 1000자)
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<InquiryCreateResponse> createInquiry(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody InquiryCreateRequest request
    ) {
        return DataResponse.of(StatusCode.CREATED, inquiryService.createInquiry(memberId, request));
    }
}
