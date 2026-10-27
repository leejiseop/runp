package com.runb.api.modules.mannerscore.dto;

/**
 * 매너 평가 값. DB(mannerscore_vote.is_like)에는 true/false 로 저장한다
 */
public enum MannerEvaluation {
    LIKE,
    DISLIKE;

    public boolean isLike() {
        return this == LIKE;
    }
}
