package com.runb.api.modules.crew.controller;

import com.runb.api.modules.crew.dto.CrewCommentRequest;
import com.runb.api.modules.crew.dto.CrewCommentResponse;
import com.runb.api.modules.crew.dto.CrewCommentSliceResponse;
import com.runb.api.modules.crew.service.CrewCommentService;
import com.runb.api.response.DataResponse;
import com.runb.api.response.StatusCode;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/crews/{crewId}/comments")
public class CrewCommentController {

    private final CrewCommentService crewCommentService;

    @GetMapping
    public DataResponse<CrewCommentSliceResponse> getComments(
            @PathVariable Long crewId,
            @AuthenticationPrincipal Long memberId,
            @RequestParam(required = false) Long cursor,
            @RequestParam(required = false) Integer size
    ) {
        return DataResponse.of(crewCommentService.getComments(crewId, memberId, cursor, size));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataResponse<CrewCommentResponse> createComment(
            @PathVariable Long crewId,
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody CrewCommentRequest request
    ) {
        return DataResponse.of(StatusCode.CREATED, crewCommentService.createComment(crewId, memberId, request.content()));
    }

    @PatchMapping("/{commentId}")
    public DataResponse<CrewCommentResponse> updateComment(
            @PathVariable Long crewId,
            @PathVariable Long commentId,
            @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody CrewCommentRequest request
    ) {
        return DataResponse.of(crewCommentService.updateComment(crewId, commentId, memberId, request.content()));
    }

    @DeleteMapping("/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(
            @PathVariable Long crewId,
            @PathVariable Long commentId,
            @AuthenticationPrincipal Long memberId
    ) {
        crewCommentService.deleteComment(crewId, commentId, memberId);
    }
}
