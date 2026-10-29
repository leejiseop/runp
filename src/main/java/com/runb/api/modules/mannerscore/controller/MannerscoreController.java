package com.runb.api.modules.mannerscore.controller;

import com.runb.api.modules.mannerscore.dto.MyMannerscoreResponse;
import com.runb.api.modules.mannerscore.service.MannerscoreService;
import com.runb.api.response.DataResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/mannerscores")
public class MannerscoreController {

    private final MannerscoreService mannerscoreService;

    /**
     * 내 매너점수 조회 (access token 필요)
     * 요청: GET /api/mannerscores/me
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": { "score": 100, "minScore": 0, "maxScore": 200 } }
     * 실패: HTTP 401 (토큰 없음), 404 (탈퇴한 회원)
     */
    @GetMapping("/me")
    public DataResponse<MyMannerscoreResponse> getMyMannerscore(@AuthenticationPrincipal Long memberId) {
        return DataResponse.of(mannerscoreService.getMyMannerscore(memberId));
    }
}
