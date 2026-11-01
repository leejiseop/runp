package com.runb.api.modules.running.controller;

import com.runb.api.modules.running.dto.RunningFinishRequest;
import com.runb.api.modules.running.dto.RunningFinishResponse;
import com.runb.api.modules.running.dto.RunningReadyResponse;
import com.runb.api.modules.running.dto.RunningStartRequest;
import com.runb.api.modules.running.dto.RunningStartResponse;
import com.runb.api.modules.running.service.RunningRecordService;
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

    // 준비 정보: 약속·시작 가능·마감 시각, 출발·도착 좌표와 반경, 서버 시각 (참가자만)
    @GetMapping("/ready")
    public DataResponse<RunningReadyResponse> ready(
            @PathVariable Long crewId,
            @AuthenticationPrincipal Long memberId
    ) {
        return DataResponse.of(runningRecordService.getReady(crewId, memberId));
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
