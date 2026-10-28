package com.runb.api.modules.crew.dto;

import com.runb.api.modules.crew.entity.CrewComment;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * @param authorNickname 작성자의 이 모임 랜덤 닉네임. 참가를 취소한 사람도 닉네임 그대로
 * @param mine           내가 쓴 댓글인지 (수정·삭제 버튼 노출용)
 * @param createdAt      작성 일시 (+09:00). 기존 데이터는 null 일 수 있음
 */
public record CrewCommentResponse(
        Long commentId,
        Long memberId,
        String content,
        String authorNickname,
        boolean mine,
        OffsetDateTime createdAt
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    public CrewCommentResponse {
        if (createdAt != null) {
            createdAt = createdAt.atZoneSameInstant(SEOUL).toOffsetDateTime();
        }
    }

    public static CrewCommentResponse from(CrewComment comment, String authorNickname, Long viewerId) {
        return new CrewCommentResponse(
                comment.getId(),
                comment.getMember().getId(),
                comment.getContent(),
                authorNickname,
                comment.isWrittenBy(viewerId),
                comment.getCreatedAt()
        );
    }
}
