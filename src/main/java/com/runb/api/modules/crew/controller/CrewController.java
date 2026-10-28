package com.runb.api.modules.crew.controller;

import com.runb.api.modules.crew.dto.CrewCreateRequest;
import com.runb.api.modules.crew.dto.CrewCreateResponse;
import com.runb.api.modules.crew.service.CrewService;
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
 * 모임 API
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/crews")
public class CrewController {

    private final CrewService crewService;

    /**
     * 모임 개설: 코스 상세의 "함께 뛸 사람 모집" 버튼에서 호출
     * 요청: POST /api/crews (본문: CrewCreateRequest 모양의 JSON, 코스 ID 는 본문의 courseId)
     * 응답: HTTP 201 + { "code": 201, "message": "Created", "data": CrewCreateResponse }
     * 로그인 필요 (Authorization: Bearer {access token}). 토큰이 없으면 SecurityConfig 에서 401
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<CrewCreateResponse> createCrew(
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody CrewCreateRequest request
    ) {
        CrewCreateResponse response = crewService.createCrew(memberId, request);
        return DataResponse.of(StatusCode.CREATED, response);
    }
}
