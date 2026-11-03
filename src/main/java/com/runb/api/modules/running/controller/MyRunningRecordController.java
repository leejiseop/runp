package com.runb.api.modules.running.controller;

import com.runb.api.modules.running.dto.ActiveRunningRecordResponse;
import com.runb.api.modules.running.dto.MyRunningRecordListResponse;
import com.runb.api.modules.running.service.RunningRecordService;
import com.runb.api.response.DataResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내가 달린 코스 API (access token 필요)
 * 내가 만든 코스·내가 쓴 후기와 같이 내 것 조회는 /api/members/me 아래에 둔다
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members/me/running-records")
public class MyRunningRecordController {

    private final RunningRecordService runningRecordService;

    /**
     * 내가 달린 코스 목록 (최근에 끝난 순)
     * 요청: GET /api/members/me/running-records?cursor={cursor}&size={size} (모두 선택)
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": MyRunningRecordListResponse }
     * 실패: HTTP 400 (INVALID_PAGE_SIZE, INVALID_CURSOR), 401 (토큰 없음)
     */
    @GetMapping
    public DataResponse<MyRunningRecordListResponse> getMyRunningRecords(
            @AuthenticationPrincipal Long memberId,
            @RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "10") int size
    ) {
        return DataResponse.of(runningRecordService.getMyRunningRecords(memberId, cursor, size));
    }

    /**
     * 내 진행 중 러닝 기록 (화면이 기록 ID 를 잃었을 때 정리하려고 조회)
     * 요청: GET /api/members/me/running-records/active
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": ActiveRunningRecordResponse | null }
     * 실패: HTTP 401 (토큰 없음)
     */
    @GetMapping("/active")
    public DataResponse<ActiveRunningRecordResponse> getActiveRunningRecord(@AuthenticationPrincipal Long memberId) {
        return DataResponse.of(runningRecordService.getActiveRunningRecord(memberId));
    }

    /**
     * 진행 중 러닝 기록 포기 (soft delete → 새로 시작할 수 있음)
     * 요청: POST /api/members/me/running-records/{recordId}/abandon
     * 응답: HTTP 204
     * 실패: HTTP 401 · 403 (NOT_MY_RUNNING_RECORD) · 404 (RUNNING_RECORD_NOT_FOUND, 이미 정리됨 포함) · 409 (RUNNING_ALREADY_FINISHED)
     */
    @PostMapping("/{recordId}/abandon")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void abandon(@PathVariable Long recordId, @AuthenticationPrincipal Long memberId) {
        runningRecordService.abandon(recordId, memberId);
    }
}
