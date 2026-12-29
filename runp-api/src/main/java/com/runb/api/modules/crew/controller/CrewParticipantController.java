package com.runb.api.modules.crew.controller;

import com.runb.api.modules.crew.dto.CrewJoinResponse;
import com.runb.api.modules.crew.service.CrewParticipantService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 모임 참가·나가기 API
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/crews/{crewId}/participants")
public class CrewParticipantController {

    private final CrewParticipantService crewParticipantService;

    /**
     * 모임 참가: 모임 목록의 [참가] 버튼에서 호출. 성공하면 프론트는 대기화면으로 이동
     * 요청: POST /api/crews/{crewId}/participants (본문 없음)
     * 응답: HTTP 201 + { "code": 201, "message": "Created", "data": CrewJoinResponse }
     * - 404 CREW_NOT_FOUND, 409 ALREADY_JOINED / RECRUITMENT_CLOSED / CREW_FULL / ALREADY_IN_OTHER_CREW,
     *   403 MANNER_SCORE_TOO_LOW (여러 개에 걸리면 이 순서대로 먼저 걸린 것)
     * 로그인 필요 (토큰이 없으면 SecurityConfig 에서 401)
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<CrewJoinResponse> join(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long crewId
    ) {
        return DataResponse.of(StatusCode.CREATED, crewParticipantService.join(crewId, memberId));
    }

    /**
     * 모임 나가기: 대기화면 [참가 취소]/[모임 나가기] 안내창에서 [예]를 누를 때 호출. 성공하면 프론트는 목록으로 이동
     * 요청: DELETE /api/crews/{crewId}/participants/me
     * 응답: HTTP 204 (본문 없음). 방장 위임이나 모임 자동 삭제까지 끝난 상태
     * - 404 CREW_NOT_FOUND, 403 NOT_CREW_PARTICIPANT, 409 CREW_ALREADY_STARTED / CONFIRM_DEADLINE_PASSED
     * 로그인 필요
     */
    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(
            @AuthenticationPrincipal Long memberId,
            @PathVariable Long crewId
    ) {
        crewParticipantService.leave(crewId, memberId);
    }
}
