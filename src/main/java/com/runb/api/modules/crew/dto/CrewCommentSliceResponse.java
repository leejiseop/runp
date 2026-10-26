package com.runb.api.modules.crew.dto;

import java.util.List;

public record CrewCommentSliceResponse(
        List<CrewCommentResponse> comments,
        Long nextCursor,
        boolean hasNext
) {
}
