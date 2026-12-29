package com.runb.api.modules.crew.dto;

import com.runb.api.modules.crew.entity.CrewComment;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * 작성자 회원 id 는 내보내지 않는다 (내 댓글 여부는 mine, 수정·삭제 권한은 서버가 토큰으로 확인)
 *
 * @param authorNickname 작성자의 이 모임 랜덤 닉네임. 참가를 취소한 사람도 닉네임 그대로
 * @param isHost         작성자가 이 모임 방장인지 (모임 대기화면 participants[].isHost 와 같은 이름)
 * @param mine           내가 쓴 댓글인지 (수정·삭제 버튼 노출용)
 * @param createdAt      작성 일시 (+09:00). 기존 데이터는 null 일 수 있음
 */
public record CrewCommentResponse(
        Long commentId,
        String content,
        String authorNickname,
        boolean isHost,
        boolean mine,
        OffsetDateTime createdAt
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    public CrewCommentResponse {
        if (createdAt != null) {
            createdAt = createdAt.atZoneSameInstant(SEOUL).toOffsetDateTime();
        }
    }

    public static CrewCommentResponse from(CrewComment comment, String authorNickname, boolean isHost, Long viewerId) {
        return new CrewCommentResponse(
                comment.getId(),
                comment.getContent(),
                authorNickname,
                isHost,
                comment.isWrittenBy(viewerId),
                comment.getCreatedAt()
        );
    }
}
