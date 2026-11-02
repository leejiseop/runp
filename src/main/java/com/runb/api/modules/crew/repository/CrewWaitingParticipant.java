package com.runb.api.modules.crew.repository;

/**
 * 모임 대기화면(CrewParticipantRepository.findWaitingParticipants)에서 DB에서 꺼낸 참가자 한 명의 원본 값
 * memberId 는 본인 여부(isMe) 계산에만 쓰고 응답에는 내보내지 않는다
 *
 * @param blocked     로그인한 회원이 이 참가자를 차단했는지 (해제한 차단은 제외)
 * @param mannerScore 이 참가자의 매너점수. 매너점수 기록이 없으면 null (응답에서 기본 점수로 바꾼다)
 */
public record CrewWaitingParticipant(
        Long memberId,
        String nickname,
        Boolean isHost,
        Boolean blocked,
        Integer mannerScore
) {
}
