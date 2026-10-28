package com.runb.api.modules.crew.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 모임마다 쓰는 랜덤 닉네임 목록을 만든다 (예: "달리는 치타", "쉬어가는 표범")
 * "형용사 + 동물" 조합 중 겹치지 않게 count 개를 뽑는다
 */
@Component
public class CrewNicknameGenerator {

    private static final List<String> ADJECTIVES = List.of(
            "달리는", "날쌘", "질주하는", "느긋한", "쉬어가는", "힘찬", "가벼운", "씩씩한", "상쾌한", "꾸준한"
    );

    private static final List<String> ANIMALS = List.of(
            "치타", "토끼", "말", "거북이", "표범", "사슴", "여우", "늑대", "다람쥐", "타조"
    );

    public List<String> generate(int count) {
        List<String> candidates = new ArrayList<>(ADJECTIVES.size() * ANIMALS.size());
        for (String adjective : ADJECTIVES) {
            for (String animal : ANIMALS) {
                candidates.add(adjective + " " + animal);
            }
        }
        if (count > candidates.size()) {
            throw new IllegalArgumentException("닉네임 후보보다 많은 인원입니다: " + count);
        }

        Collections.shuffle(candidates);
        return List.copyOf(candidates.subList(0, count));
    }
}
