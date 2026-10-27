package com.runb.api.modules.mannerscore.entity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 매너점수 = 100 + 100 × (좋아요 − 싫어요) / (좋아요 + 싫어요), 좋아요·싫어요는 초기값 20이 포함된 수
 */
class MannerscoreTest {

    @Test
    void 초기값은_좋아요_20_싫어요_20_점수_100() {
        Mannerscore mannerscore = Mannerscore.createDefault(null);

        assertThat(mannerscore.getLikeCount()).isEqualTo(20);
        assertThat(mannerscore.getDislikeCount()).isEqualTo(20);
        assertThat(mannerscore.getScore()).isEqualTo(100);
        assertThat(Mannerscore.calculateScore(20, 20)).isEqualTo(100);
    }

    @Test
    void 좋아요가_많으면_100점보다_높고_싫어요가_많으면_낮다() {
        assertThat(Mannerscore.calculateScore(23, 21)).isEqualTo(105);    // 100 + 100 × 2/44
        assertThat(Mannerscore.calculateScore(21, 23)).isEqualTo(95);     // 100 − 100 × 2/44
    }

    @Test
    void 최대_1000표가_한쪽으로_몰려도_0_200_사이() {
        assertThat(Mannerscore.calculateScore(1020, 20)).isEqualTo(196);
        assertThat(Mannerscore.calculateScore(20, 1020)).isEqualTo(4);
    }

    @Test
    void applyVotes_는_받은_수에_초기값_20을_더해_저장하고_점수를_다시_계산한다() {
        Mannerscore mannerscore = Mannerscore.createDefault(null);

        mannerscore.applyVotes(3, 1);

        assertThat(mannerscore.getLikeCount()).isEqualTo(23);
        assertThat(mannerscore.getDislikeCount()).isEqualTo(21);
        assertThat(mannerscore.getScore()).isEqualTo(105);
    }
}
