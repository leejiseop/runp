package com.runb.api.modules.auth.oauth;

import com.runb.api.exception.BadRequestException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** 등록된 OAuthVerifier 구현체를 제공사별로 찾아 준다. 구현체를 추가하면 여기는 고치지 않아도 된다. */
@Slf4j
@Component
public class OAuthVerifierRegistry {

    private static final String UNSUPPORTED_MESSAGE = "지원하지 않는 로그인 방식입니다.";

    private final Map<OAuthProvider, OAuthVerifier> verifiers = new EnumMap<>(OAuthProvider.class);

    public OAuthVerifierRegistry(List<OAuthVerifier> verifiers) {
        for (OAuthVerifier verifier : verifiers) {
            if (this.verifiers.putIfAbsent(verifier.provider(), verifier) != null) {
                throw new IllegalStateException(verifier.provider() + " 제공사의 OAuthVerifier 가 두 개 이상입니다.");
            }
        }
    }

    public OAuthVerifier get(OAuthProvider provider) {
        OAuthVerifier verifier = verifiers.get(provider);
        if (verifier == null) {
            throw new BadRequestException(UNSUPPORTED_MESSAGE);
        }
        if (!verifier.isEnabled()) {
            log.error("{} 로그인 설정(oauth.{}.client-id)이 없어 로그인할 수 없습니다.", provider, provider.loginIdPrefix());
            throw new BadRequestException(UNSUPPORTED_MESSAGE);
        }
        return verifier;
    }
}
