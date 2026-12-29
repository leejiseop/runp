package com.runb.api.modules.mannerscore.controller;

import com.runb.api.modules.mannerscore.dto.MannerEvaluationRequest;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationResponse;
import com.runb.api.modules.mannerscore.service.MannerscoreVoteService;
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
 * 매너 점수 평가 API
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/crews/{crewId}/manner-evaluations")
public class MannerscoreVoteController {

    private final MannerscoreVoteService mannerscoreVoteService;

    /**
     * 함께 뛴 참가자 평가 (점수 반영은 1~3일 뒤 랜덤)
     * 요청: POST /api/crews/{crewId}/manner-evaluations (본문: MannerEvaluationRequest 모양의 JSON)
     * 응답: HTTP 201 + { "code": 201, "message": "Created", "data": MannerEvaluationResponse }
     * 2주 안에 이미 평가한 상대면 HTTP 409 + data.nextEvaluableAt 로 다시 평가할 수 있는 시각을 알려준다
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<MannerEvaluationResponse> evaluate(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long crewId,
            @Valid @RequestBody MannerEvaluationRequest request
    ) {
        MannerEvaluationResponse response = mannerscoreVoteService.evaluate(memberId, crewId, request);
        return DataResponse.of(StatusCode.CREATED, response);
    }
}
