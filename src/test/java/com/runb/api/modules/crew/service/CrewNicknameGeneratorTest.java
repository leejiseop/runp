package com.runb.api.modules.crew.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class CrewNicknameGeneratorTest {

    private static final List<String> ADJECTIVES = List.of(
            "달리는", "날쌘", "질주하는", "느긋한", "쉬어가는", "힘찬", "가벼운", "씩씩한", "상쾌한", "꾸준한");
    private static final List<String> ANIMALS = List.of(
            "치타", "토끼", "말", "거북이", "표범", "사슴", "여우", "늑대", "다람쥐", "타조");

    private final CrewNicknameGenerator generator = new CrewNicknameGenerator();

    @Test
    @DisplayName("요청한 개수만큼 겹치지 않는 닉네임을 만든다")
    void generate_uniqueNicknames() {
        List<String> nicknames = generator.generate(4);

        assertThat(nicknames).hasSize(4).doesNotHaveDuplicates();
        assertThat(nicknames).allSatisfy(nickname -> assertThat(nickname).matches("\\S+ \\S+").hasSizeLessThanOrEqualTo(30));
    }

    @RepeatedTest(20)
    @DisplayName("현재 참가자와 형용사·동물이 겹치지 않고, 쓰였던 닉네임과 전체가 겹치지 않는다")
    void pick_avoidsCurrentWordsAndUsedNicknames() {
        List<String> current = List.of("달리는 치타", "날쌘 토끼", "질주하는 말");
        List<String> used = new ArrayList<>(current);
        used.addAll(List.of("느긋한 거북이", "힘찬 늑대", "가벼운 사슴"));

        String nickname = generator.pick(current, used);

        String[] parts = nickname.split(" ");
        assertThat(parts).hasSize(2);
        assertThat(parts[0]).isIn(ADJECTIVES).isNotIn("달리는", "날쌘", "질주하는");
        assertThat(parts[1]).isIn(ANIMALS).isNotIn("치타", "토끼", "말");
        assertThat(nickname).isNotIn(used);
    }

    @Test
    @DisplayName("이력 조건을 만족하는 후보가 하나뿐이면 그것을 고른다")
    void pick_onlyRemainingCandidate() {
        // 현재 참가자가 형용사 9개·동물 9개를 쓰고 있으면 후보는 "꾸준한 타조" 하나
        List<String> current = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            current.add(ADJECTIVES.get(i) + " " + ANIMALS.get(i));
        }

        assertThat(generator.pick(current, current)).isEqualTo("꾸준한 타조");
    }

    @Test
    @DisplayName("이력 조건을 만족하는 후보가 없으면 이력 조건만 빼고 고른다")
    void pick_fallsBackWhenHistoryExhausted() {
        List<String> current = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            current.add(ADJECTIVES.get(i) + " " + ANIMALS.get(i));
        }
        List<String> used = new ArrayList<>(current);
        used.add("꾸준한 타조");

        assertThat(generator.pick(current, used)).isEqualTo("꾸준한 타조");
    }
}
