package com.runb.api.modules.terms.controller;

import com.runb.api.modules.terms.dto.TermsCreateRequest;
import com.runb.api.modules.terms.dto.TermsCreateResponse;
import com.runb.api.modules.terms.service.TermsService;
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

/**
 * 관리자 약관 API (access token 필요. 관리자 여부는 Service 에서 AdminValidator 로 검사)
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/terms")
public class AdminTermsController {

    private final TermsService termsService;

    /**
     * 약관 생성 (최초 개정본 포함)
     * 요청: POST /api/admin/terms (본문: TermsCreateRequest 모양의 JSON)
     * 응답: HTTP 201 + { "code": 201, "message": "Created", "data": TermsCreateResponse }
     * - 400: 필수 값이 없거나 길이 초과, 정의되지 않은 type
     * - 403: 관리자 권한이 없음
     * - 409: 같은 type 의 약관이 이미 있음 (새 개정본은 POST /api/admin/terms/{termsId}/revisions)
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<TermsCreateResponse> createTerms(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody TermsCreateRequest request
    ) {
        return DataResponse.of(StatusCode.CREATED, termsService.createTerms(memberId, request));
    }
}
