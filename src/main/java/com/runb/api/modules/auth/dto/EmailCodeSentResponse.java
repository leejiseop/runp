package com.runb.api.modules.auth.dto;

/**
 * 인증번호를 보낸 결과 (아이디·비밀번호 찾기 공통). 시간은 초 단위다.
 * 가입된 이메일인지와 상관없이 같은 값이 나간다 (가입 여부를 알려주지 않는다).
 *
 * @param expiresIn         인증번호 유효 시간 — 화면의 남은 시간 표시용
 * @param resendAvailableIn 이 시간이 지나야 인증번호를 다시 받을 수 있다 — [다시 받기] 버튼을 막아 두는 시간
 */
public record EmailCodeSentResponse(
        long expiresIn,
        long resendAvailableIn
) {
}
