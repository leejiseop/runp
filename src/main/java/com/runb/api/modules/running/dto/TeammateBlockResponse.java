package com.runb.api.modules.running.dto;

/**
 * 같이 뛴 동료 차단 성공(201) 응답. 회원 ID 대신 요청한 targetKey 를 그대로 돌려준다
 *
 * @param targetKey 차단한 동료의 익명 키 (요청 경로 그대로)
 * @param blocked   차단 상태 (항상 true)
 */
public record TeammateBlockResponse(
        String targetKey,
        boolean blocked
) {
}
