package com.runb.api.modules.running.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TeammateKeyCodecTest {

    private final TeammateKeyCodec codec = new TeammateKeyCodec("test-secret-for-teammate-key-0123456789");

    @Test
    @DisplayName("같은 모임·회원이면 항상 같은 키, 22자 base64url")
    void sameInputSameKey() {
        String key = codec.encode(102L, 101L);

        assertThat(codec.encode(102L, 101L)).isEqualTo(key);
        assertThat(key).hasSize(22).matches("[A-Za-z0-9_-]+");
    }

    @Test
    @DisplayName("모임이 다르면 같은 사람도 키가 다르다")
    void differentCrewDifferentKey() {
        assertThat(codec.encode(102L, 101L)).isNotEqualTo(codec.encode(103L, 101L));
        assertThat(codec.encode(102L, 101L)).isNotEqualTo(codec.encode(102L, 103L));
    }

    @Test
    @DisplayName("키에 모임·회원 ID 가 그대로 드러나지 않는다")
    void keyHidesIds() {
        String key = codec.encode(102L, 1012345L);

        assertThat(key).doesNotContain("1012345").doesNotContain("102:");
    }

    @Test
    @DisplayName("비밀값이 다르면 키가 다르다 (서버 비밀값 없이 만들 수 없다)")
    void differentSecretDifferentKey() {
        TeammateKeyCodec other = new TeammateKeyCodec("other-secret-for-teammate-key-0123456789");

        assertThat(other.encode(102L, 101L)).isNotEqualTo(codec.encode(102L, 101L));
    }

    @Test
    @DisplayName("matches: 맞는 키만 true, 다른 회원·null 은 false")
    void matches() {
        String key = codec.encode(102L, 101L);

        assertThat(codec.matches(key, 102L, 101L)).isTrue();
        assertThat(codec.matches(key, 102L, 103L)).isFalse();
        assertThat(codec.matches(null, 102L, 101L)).isFalse();
    }
}
