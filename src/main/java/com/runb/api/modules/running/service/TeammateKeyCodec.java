package com.runb.api.modules.running.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 같이 뛴 팀원을 가리키는 익명 키 (targetKey)
 * 회원 ID 를 응답에 내보내지 않으려고, 모임 + 회원 ID 를 서버 비밀값으로 서명(HMAC-SHA256)한 값의 앞부분을 쓴다.
 * - 키에서 회원 ID 를 거꾸로 알아낼 수 없고, 모임이 다르면 같은 사람도 키가 다르다
 * - 저장하지 않는다. 서버가 그 모임 참가자마다 다시 계산해서 맞는 사람을 찾는다 (정원이 작아 비용이 적다)
 * - 입력 앞에 용도 접두어를 붙여서, 같은 비밀값(jwt.secret)으로 만든 다른 서명과 섞이지 않게 한다
 * targetKey 는 로그에 남기지 않는다
 */
@Component
public class TeammateKeyCodec {

    private static final String ALGORITHM = "HmacSHA256";
    // 용도 구분 접두어: "runp-teammate-key:" + crewId + ":" + memberId 를 서명한다
    private static final String PURPOSE_PREFIX = "runp-teammate-key:";
    // 키 길이: 서명 32바이트 중 앞 16바이트(128비트)만 쓴다 → base64url 22자
    private static final int KEY_BYTES = 16;

    private final SecretKeySpec secretKey;

    public TeammateKeyCodec(@Value("${jwt.secret}") String secret) {
        this.secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
    }

    public String encode(Long crewId, Long memberId) {
        byte[] signature = sign(PURPOSE_PREFIX + crewId + ":" + memberId);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOf(signature, KEY_BYTES));
    }

    // 시간 차로 키를 추측하지 못하게 고정 시간 비교
    public boolean matches(String targetKey, Long crewId, Long memberId) {
        if (targetKey == null) {
            return false;
        }
        return MessageDigest.isEqual(
                encode(crewId, memberId).getBytes(StandardCharsets.UTF_8),
                targetKey.getBytes(StandardCharsets.UTF_8));
    }

    private byte[] sign(String message) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(secretKey);
            return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            // HmacSHA256 은 모든 JDK 에 있어서 정상이면 나오지 않는다
            throw new IllegalStateException("팀원 키를 만들 수 없습니다.", e);
        }
    }
}
