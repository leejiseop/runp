package com.runb.api.modules.auth.repository;

/**
 * 저장해 둔 이메일 인증번호 (EmailCodeRepository)
 *
 * @param memberId 인증번호를 맞히면 찾아 줄 회원. 가입된 회원이 없는 이메일이면 null
 *                 (그때도 인증번호를 저장해 둬서, 인증번호를 확인하는 단계에서 가입 여부가 드러나지 않게 한다)
 * @param code     6자리 숫자
 */
public record EmailCode(
        Long memberId,
        String code
) {

    private static final String SEPARATOR = ":";

    // Redis 값: "{memberId}:{code}", 회원이 없으면 ":{code}"
    String toValue() {
        return (memberId == null ? "" : memberId) + SEPARATOR + code;
    }

    static EmailCode fromValue(String value) {
        String[] parts = value.split(SEPARATOR, 2);
        Long memberId = parts[0].isEmpty() ? null : Long.valueOf(parts[0]);
        return new EmailCode(memberId, parts[1]);
    }

    // 인증번호가 로그에 남지 않도록 toString 에서 가린다.
    @Override
    public String toString() {
        return "EmailCode[memberId=" + memberId + ", code=***]";
    }
}
