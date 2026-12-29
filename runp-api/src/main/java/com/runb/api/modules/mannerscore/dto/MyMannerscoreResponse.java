package com.runb.api.modules.mannerscore.dto;

/**
 * 내 매너점수 조회(GET /api/mannerscores/me) 응답 양식
 * 점수는 투표가 반영(1~2일 뒤, MannerscoreScheduler)된 값이다. 아직 반영 전인 투표는 들어 있지 않다.
 * 점수 범위(0 ~ 200)는 고정 값이라 내려주지 않는다 — 프론트가 상수로 갖고 있다 (runp-web constants/user.js)
 */
public record MyMannerscoreResponse(
        int score       // 현재 매너점수 (0 ~ 200)
) {
}
