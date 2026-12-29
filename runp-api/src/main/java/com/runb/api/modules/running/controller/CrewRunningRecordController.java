package com.runb.api.modules.running.controller;

import com.runb.api.modules.running.dto.RunningCourseAreaResponse;
import com.runb.api.modules.running.dto.RunningFinishRequest;
import com.runb.api.modules.running.dto.RunningFinishResponse;
import com.runb.api.modules.running.dto.RunningReadyResponse;
import com.runb.api.modules.running.dto.RunningStartRequest;
import com.runb.api.modules.running.dto.RunningStartResponse;
import com.runb.api.modules.running.dto.TeammateBlockResponse;
import com.runb.api.modules.running.dto.TeammateEvaluationRequest;
import com.runb.api.modules.running.dto.TeammateEvaluationResponse;
import com.runb.api.modules.running.dto.TeammateResponse;
import com.runb.api.modules.running.service.RunningCourseAreaService;
import com.runb.api.modules.running.service.RunningRecordService;
import com.runb.api.modules.running.service.RunningTeammateService;
import java.util.List;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/crews/{crewId}/running-records")
public class CrewRunningRecordController {

    private final RunningRecordService runningRecordService;
    private final RunningTeammateService runningTeammateService;
    private final RunningCourseAreaService runningCourseAreaService;

    // 같이 뛴 팀원 목록: 익명 키·닉네임·러닝 종료 여부·내 평가·차단 여부 (나 제외, 참가자만). 회원 ID 는 내보내지 않는다
    @GetMapping("/teammates")
    public DataResponse<List<TeammateResponse>> teammates(
            @PathVariable Long crewId,
            @AuthenticationPrincipal Long memberId
    ) {
        return DataResponse.of(runningTeammateService.getTeammates(crewId, memberId));
    }

    // 팀원 평가: targetKey 를 회원 ID 로 바꿔 매너 평가 서비스에 넘긴다 (에러는 그쪽 그대로)
    @PostMapping("/teammates/{targetKey}/evaluation")
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<TeammateEvaluationResponse> evaluateTeammate(
            @PathVariable Long crewId,
            @PathVariable String targetKey,
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody TeammateEvaluationRequest request
    ) {
        return DataResponse.of(StatusCode.CREATED,
                runningTeammateService.evaluate(crewId, memberId, targetKey, request.evaluation()));
    }

    // 준비 정보: 약속·시작 가능·마감 시각, 출발·도착 좌표와 반경, 서버 시각 (참가자만)
    @GetMapping("/ready")
    public DataResponse<RunningReadyResponse> ready(
            @PathVariable Long crewId,
            @AuthenticationPrincipal Long memberId
    ) {
        return DataResponse.of(runningRecordService.getReady(crewId, memberId));
    }

    // 동료 차단: 이 모임과 함께 저장한다 (차단 목록 GET /api/members/me/blocks 에 나온다)
    @PostMapping("/teammates/{targetKey}/block")
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<TeammateBlockResponse> blockTeammate(
            @PathVariable Long crewId,
            @PathVariable String targetKey,
            @AuthenticationPrincipal Long memberId
    ) {
        return DataResponse.of(StatusCode.CREATED, runningTeammateService.block(crewId, memberId, targetKey));
    }

    // 동료 차단 해제 (soft delete). 차단 목록 화면의 해제(DELETE /api/members/me/blocks/{blockId})와 같은 결과
    @DeleteMapping("/teammates/{targetKey}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblockTeammate(
            @PathVariable Long crewId,
            @PathVariable String targetKey,
            @AuthenticationPrincipal Long memberId
    ) {
        runningTeammateService.unblock(crewId, memberId, targetKey);
    }

    // 완주 판정 범위: 코스 선 주변 띠 다각형 (참가자만). 진행 화면 지도에 그린다
    @GetMapping("/course-area")
    public DataResponse<RunningCourseAreaResponse> courseArea(
            @PathVariable Long crewId,
            @AuthenticationPrincipal Long memberId
    ) {
        return DataResponse.of(runningCourseAreaService.getCourseArea(crewId, memberId));
    }

    @PostMapping("/start")
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<RunningStartResponse> start(
            @PathVariable Long crewId,
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody RunningStartRequest request
    ) {
        return DataResponse.of(StatusCode.CREATED, runningRecordService.start(crewId, memberId, request));
    }

    @PostMapping("/{recordId}/finish")
    public DataResponse<RunningFinishResponse> finish(
            @PathVariable Long crewId,
            @PathVariable Long recordId,
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody RunningFinishRequest request
    ) {
        return DataResponse.of(runningRecordService.finish(crewId, recordId, memberId, request));
    }
}
