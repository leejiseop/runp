package com.runb.api.modules.crew.dto;

import com.runb.api.modules.crew.entity.CrewComment;

public record CrewCommentResponse(
        Long commentId,
        Long memberId,
        String content
) {
    public static CrewCommentResponse from(CrewComment comment) {
        return new CrewCommentResponse(
                comment.getCommentId(),
                comment.getMember().getId(),
                comment.getContent()
        );
    }
}
