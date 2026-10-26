package com.runb.api.modules.crew.controller;

import com.runb.api.modules.crew.dto.CrewCommentRequest;
import com.runb.api.modules.crew.dto.CrewCommentResponse;
import com.runb.api.modules.crew.dto.CrewCommentSliceResponse;
import com.runb.api.modules.crew.service.CrewCommentService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import com.runb.api.response.StatusResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// TODO: 로그인 기능(USR-03/06) 구현 후 X-Member-Id 헤더 대신 토큰의 memberId를 사용할 것.
//       헤더는 클라이언트가 마음대로 바꿀 수 있으므로 운영 배포 전 반드시 제거해야 한다.
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/crews/{crewId}/comments")
public class CrewCommentController {

    private final CrewCommentService crewCommentService;

    @GetMapping
    public DataResponse<CrewCommentSliceResponse> getComments(
            @PathVariable Long crewId,
            @RequestHeader("X-Member-Id") Long memberId,
            @RequestParam(required = false) Long cursor,
            @RequestParam(required = false) Integer size
    ) {
        return DataResponse.of(crewCommentService.getComments(crewId, memberId, cursor, size));
    }

    @PostMapping
    public ResponseEntity<DataResponse<CrewCommentResponse>> createComment(
            @PathVariable Long crewId,
            @RequestHeader("X-Member-Id") Long memberId,
            @Valid @RequestBody CrewCommentRequest request
    ) {
        CrewCommentResponse response = crewCommentService.createComment(crewId, memberId, request.content());
        return ResponseEntity.status(HttpStatus.CREATED).body(DataResponse.of(StatusCode.CREATED, response));
    }

    @PatchMapping("/{commentId}")
    public DataResponse<CrewCommentResponse> updateComment(
            @PathVariable Long crewId,
            @PathVariable Long commentId,
            @RequestHeader("X-Member-Id") Long memberId,
            @Valid @RequestBody CrewCommentRequest request
    ) {
        return DataResponse.of(crewCommentService.updateComment(crewId, commentId, memberId, request.content()));
    }

    @DeleteMapping("/{commentId}")
    public StatusResponse deleteComment(
            @PathVariable Long crewId,
            @PathVariable Long commentId,
            @RequestHeader("X-Member-Id") Long memberId
    ) {
        crewCommentService.deleteComment(crewId, commentId, memberId);
        return StatusResponse.of(200);
    }
}
