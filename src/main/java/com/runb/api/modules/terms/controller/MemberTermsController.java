package com.runb.api.modules.terms.controller;

import com.runb.api.modules.terms.dto.ConsentCreateRequest;
import com.runb.api.modules.terms.dto.ConsentListResponse;
import com.runb.api.modules.terms.dto.TermsConsentStatusListResponse;
import com.runb.api.modules.terms.service.MemberTermsService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 약관 동의 API (access token 필요)
 * 대상 회원은 경로가 아니라 토큰의 회원 id 로 정한다.
 * 조회(/api/members/me/terms)와 동의·취소(/api/users/me/consents)의 경로 앞부분이 달라 메서드마다 전체 경로를 적는다.
 */
@RestController
@RequiredArgsConstructor
public class MemberTermsController {

    private final MemberTermsService memberTermsService;

    /**
     * 내 약관 동의 내역 조회 (약관별, 최신 개정본 기준)
     * 요청: GET /api/members/me/terms
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": TermsConsentStatusListResponse }
     */
    @GetMapping("/api/members/me/terms")
    public DataResponse<TermsConsentStatusListResponse> getMyConsents(@AuthenticationPrincipal Long memberId) {
        return DataResponse.of(memberTermsService.getMyConsents(memberId));
    }

    /**
     * 약관 동의
     * 요청: POST /api/users/me/consents (본문: { "termsRevisionIds": [3, 5] })
     * 응답: HTTP 201 + { "code": 201, "message": "Created", "data": ConsentListResponse }
     * - 400: 목록이 비었거나 중복 ID 가 있음, 최신 개정본이 아님
     * - 404: 존재하지 않는 개정본 ID 가 있음
     * - 409: 이미 동의 중인 개정본이 있음
     */
    @PostMapping("/api/users/me/consents")
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<ConsentListResponse> agree(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody ConsentCreateRequest request
    ) {
        return DataResponse.of(StatusCode.CREATED, memberTermsService.agree(memberId, request.termsRevisionIds()));
    }

    /**
     * 약관 동의 취소 (선택 약관만. 행을 지우지 않고 철회 시각을 기록한다)
     * 요청: DELETE /api/users/me/consents/{termsRevisionId}
     * 응답: HTTP 204, 본문 없음
     * - 403: 필수 약관은 취소할 수 없음
     * - 404: 존재하지 않는 개정본이거나, 현재 동의 중이 아님
     */
    @DeleteMapping("/api/users/me/consents/{termsRevisionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long termsRevisionId
    ) {
        memberTermsService.revoke(memberId, termsRevisionId);
    }
}
