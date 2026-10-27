package com.runb.api.modules.mannerscore.repository;

/**
 * 좋아요/싫어요 집계 쿼리(countAppliedVotes)의 결과 한 줄
 * (쿼리의 AS "likeCount" → getLikeCount(), AS "dislikeCount" → getDislikeCount())
 */
public interface MannerVoteCount {

    long getLikeCount();

    long getDislikeCount();
}
