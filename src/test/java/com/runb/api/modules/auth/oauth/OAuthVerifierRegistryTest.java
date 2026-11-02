package com.runb.api.modules.auth.oauth;

import com.runb.api.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OAuthVerifierRegistryTest {

    private static OAuthVerifier verifier(boolean enabled) {
        return new OAuthVerifier() {
            @Override
            public OAuthProvider provider() {
                return OAuthProvider.GOOGLE;
            }

            @Override
            public boolean isEnabled() {
                return enabled;
            }

            @Override
            public OAuthUserInfo verify(String token) {
                return null;
            }
        };
    }

    @Test
    void 제공사_이름은_대소문자와_관계없이_받는다() {
        assertThat(OAuthProvider.from("google")).isEqualTo(OAuthProvider.GOOGLE);
        assertThat(OAuthProvider.from("GOOGLE")).isEqualTo(OAuthProvider.GOOGLE);
        assertThat(OAuthProvider.from("kakao")).isEqualTo(OAuthProvider.KAKAO);
    }

    @Test
    void 없는_제공사_이름이면_400() {
        assertThatThrownBy(() -> OAuthProvider.from("naver"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("지원하지 않는 로그인 방식입니다.");
    }

    @Test
    void 등록된_제공사의_검증기를_돌려준다() {
        OAuthVerifier google = verifier(true);

        assertThat(new OAuthVerifierRegistry(List.of(google)).get(OAuthProvider.GOOGLE)).isSameAs(google);
    }

    @Test
    void 검증기가_없거나_설정이_없는_제공사면_400() {
        assertThatThrownBy(() -> new OAuthVerifierRegistry(List.of()).get(OAuthProvider.GOOGLE))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> new OAuthVerifierRegistry(List.of(verifier(false))).get(OAuthProvider.GOOGLE))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void 같은_제공사의_검증기가_두_개면_앱이_뜨지_않는다() {
        assertThatThrownBy(() -> new OAuthVerifierRegistry(List.of(verifier(true), verifier(true))))
                .isInstanceOf(IllegalStateException.class);
    }
}
