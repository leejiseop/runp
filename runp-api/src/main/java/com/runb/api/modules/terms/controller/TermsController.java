package com.runb.api.modules.terms.controller;

import com.runb.api.modules.terms.dto.TermsDetailResponse;
import com.runb.api.modules.terms.entity.TermsType;
import com.runb.api.modules.terms.service.TermsService;
import com.runb.api.response.DataResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/terms")
public class TermsController {

    private final TermsService termsService;

    /**
     * 약관 상세 조회 (회원가입 화면에서도 보여줘야 해서 로그인 없이 조회 가능 - SecurityConfig 에서 permitAll)
     * 요청: GET /api/terms/{termsType} (SERVICE, PRIVACY_COLLECTION, LOCATION, PRIVACY_POLICY)
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": TermsDetailResponse } (항상 최신 개정본)
     * - 400: 정의되지 않은 termsType
     * - 404: 아직 등록되지 않은 약관
     */
    @GetMapping("/{termsType}")
    public DataResponse<TermsDetailResponse> getTerms(@PathVariable TermsType termsType) {
        return DataResponse.of(termsService.getLatestTerms(termsType));
    }
}
