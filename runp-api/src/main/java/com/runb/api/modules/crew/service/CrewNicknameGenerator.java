package com.runb.api.modules.crew.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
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

    /**
     * 모임에 새로 참가하는 사람의 닉네임을 하나 뽑는다
     * - 현재 참가자와 형용사가 겹치지 않고, 동물도 겹치지 않는다
     * - 이 모임에 참가했던 사람(나간 사람 포함)과 닉네임 전체가 겹치지 않는다
     * 나간 사람이 많아 이력 조건을 만족하는 후보가 없으면, 이력 조건만 빼고 뽑는다
     * (정원이 형용사·동물 수(10)보다 작아서 현재 참가자 조건만으로는 항상 후보가 남는다)
     *
     * @param currentNicknames 현재 참가자(참가 취소하지 않은 사람)의 닉네임
     * @param usedNicknames    이 모임에서 쓰였던 닉네임 전체 (나간 사람 포함)
     */
    public String pick(Collection<String> currentNicknames, Collection<String> usedNicknames) {
        Set<String> usedAdjectives = currentNicknames.stream().map(CrewNicknameGenerator::adjectiveOf).collect(Collectors.toSet());
        Set<String> usedAnimals = currentNicknames.stream().map(CrewNicknameGenerator::animalOf).collect(Collectors.toSet());

        List<String> candidates = new ArrayList<>();
        for (String adjective : ADJECTIVES) {
            if (usedAdjectives.contains(adjective)) {
                continue;
            }
            for (String animal : ANIMALS) {
                if (!usedAnimals.contains(animal)) {
                    candidates.add(adjective + " " + animal);
                }
            }
        }

        List<String> fresh = candidates.stream().filter(nickname -> !usedNicknames.contains(nickname)).toList();
        List<String> pool = fresh.isEmpty() ? candidates : fresh;
        if (pool.isEmpty()) {
            throw new IllegalStateException("뽑을 수 있는 닉네임이 없습니다.");
        }
        return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }

    // "질주하는 말" -> "질주하는". 형용사·동물 모두 띄어쓰기가 없어서 첫 공백으로 나눈다
    private static String adjectiveOf(String nickname) {
        int space = nickname.indexOf(' ');
        return space < 0 ? nickname : nickname.substring(0, space);
    }

    private static String animalOf(String nickname) {
        int space = nickname.indexOf(' ');
        return space < 0 ? nickname : nickname.substring(space + 1);
    }
}
