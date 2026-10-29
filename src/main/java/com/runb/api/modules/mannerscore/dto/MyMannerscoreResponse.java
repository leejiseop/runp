package com.runb.api.modules.mannerscore.dto;

import com.runb.api.modules.mannerscore.entity.Mannerscore;

/**
 * 내 매너점수 조회(GET /api/mannerscores/me) 응답 양식
 * 점수는 투표가 반영(1~2일 뒤, MannerscoreScheduler)된 값이다. 아직 반영 전인 투표는 들어 있지 않다.
 * 마이페이지 게이지가 범위를 그리도록 최소·최대값도 함께 내려준다.
 */
public record MyMannerscoreResponse(
        int score,      // 현재 매너점수 (0 ~ 200)
        int minScore,   // 0
        int maxScore    // 200
) {

    public static MyMannerscoreResponse of(int score) {
        return new MyMannerscoreResponse(score, Mannerscore.MIN_SCORE, Mannerscore.MAX_SCORE);
    }
}
