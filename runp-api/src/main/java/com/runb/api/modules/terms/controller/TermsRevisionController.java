package com.runb.api.modules.terms.controller;

import com.runb.api.modules.terms.dto.TermsRevisionCreateRequest;
import com.runb.api.modules.terms.dto.TermsRevisionCreateResponse;
import com.runb.api.modules.terms.service.TermsRevisionService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 약관 개정본 API (access token 필요. 관리자 여부는 Service 에서 AdminValidator 로 검사)
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/terms/{termsId}/revisions")
public class TermsRevisionController {

    private final TermsRevisionService termsRevisionService;

    /**
     * 약관 개정본 추가 (추가한 개정본이 최신이 된다)
     * 요청: POST /api/admin/terms/{termsId}/revisions (본문: TermsRevisionCreateRequest 모양의 JSON)
     * 응답: HTTP 201 + { "code": 201, "message": "Created", "data": TermsRevisionCreateResponse }
     * - 400: 필수 값이 없거나 길이 초과
     * - 403: 관리자 권한이 없음
     * - 404: 존재하지 않는 약관
     * - 409: 같은 약관에 같은 version 이 이미 있음
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<TermsRevisionCreateResponse> addRevision(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long termsId,
            @Valid @RequestBody TermsRevisionCreateRequest request
    ) {
        return DataResponse.of(StatusCode.CREATED, termsRevisionService.addRevision(memberId, termsId, request));
    }
}
