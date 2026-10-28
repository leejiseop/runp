package com.runb.api.modules.crew.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CrewNicknameGeneratorTest {

    private final CrewNicknameGenerator generator = new CrewNicknameGenerator();

    @Test
    @DisplayName("요청한 개수만큼 겹치지 않는 닉네임을 만든다")
    void generate_uniqueNicknames() {
        List<String> nicknames = generator.generate(4);

        assertThat(nicknames).hasSize(4).doesNotHaveDuplicates();
        assertThat(nicknames).allSatisfy(nickname -> assertThat(nickname).matches("\\S+ \\S+").hasSizeLessThanOrEqualTo(30));
    }
}
