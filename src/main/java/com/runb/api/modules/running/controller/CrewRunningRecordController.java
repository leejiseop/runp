package com.runb.api.modules.running.controller;

import com.runb.api.modules.running.dto.RunningFinishRequest;
import com.runb.api.modules.running.dto.RunningFinishResponse;
import com.runb.api.modules.running.dto.RunningStartRequest;
import com.runb.api.modules.running.dto.RunningStartResponse;
import com.runb.api.modules.running.service.RunningRecordService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

// TODO: 로그인 기능(USR-03/06) 구현 후 X-Member-Id 헤더 대신 토큰의 memberId를 사용할 것.
//       헤더는 클라이언트가 마음대로 바꿀 수 있으므로 운영 배포 전 반드시 제거해야 한다.
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/crews/{crewId}/running-records")
public class CrewRunningRecordController {

    private final RunningRecordService runningRecordService;

    @PostMapping("/start")
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<RunningStartResponse> start(
            @PathVariable Long crewId,
            @RequestHeader("X-Member-Id") Long memberId,
            @Valid @RequestBody RunningStartRequest request
    ) {
        return DataResponse.of(StatusCode.CREATED, runningRecordService.start(crewId, memberId, request));
    }

    @PostMapping("/{recordId}/finish")
    public DataResponse<RunningFinishResponse> finish(
            @PathVariable Long crewId,
            @PathVariable Long recordId,
            @RequestHeader("X-Member-Id") Long memberId,
            @Valid @RequestBody RunningFinishRequest request
    ) {
        return DataResponse.of(runningRecordService.finish(crewId, recordId, memberId, request));
    }
}
