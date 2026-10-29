package com.runb.api.modules.mannerscore.entity;

import com.runb.api.global.entity.BaseEntity;
import com.runb.api.modules.member.entity.Member;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "mannerscore")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class Mannerscore extends BaseEntity {

    // 점수 기준 (명세: 기본 100, 0 ~ 200)
    public static final int BASE_SCORE = 100;
    public static final int MIN_SCORE = 0;
    public static final int MAX_SCORE = 200;
    // 좋아요·싫어요 초기값 (명세: 20/20). 투표가 없을 때 0으로 나누지 않으려는 가상 표
    public static final int INITIAL_VOTES = 20;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "mannerscore_id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "score")
    private Integer score;

    // 초기값 20 + 실제 받은 좋아요 수
    @Column(name = "like_count")
    private Integer likeCount;

    // 초기값 20 + 실제 받은 싫어요 수
    @Column(name = "dislike_count")
    private Integer dislikeCount;

    /**
     * 회원가입 때 만드는 초기 매너 점수 (좋아요 20, 싫어요 20, 점수 100)
     */
    public static Mannerscore createDefault(Member member) {
        return Mannerscore.builder()
                .member(member)
                .likeCount(INITIAL_VOTES)
                .dislikeCount(INITIAL_VOTES)
                .score(BASE_SCORE)
                .build();
    }

    /**
     * 실제 받은 좋아요/싫어요 수에 초기값 20을 더해 저장하고 점수를 다시 계산한다
     */
    public void applyVotes(int receivedLikes, int receivedDislikes) {
        this.likeCount = INITIAL_VOTES + receivedLikes;
        this.dislikeCount = INITIAL_VOTES + receivedDislikes;
        this.score = calculateScore(likeCount, dislikeCount);
    }

    /**
     * 매너점수 = 100 + 100 × (좋아요 − 싫어요) / (좋아요 + 싫어요)
     * likeCount, dislikeCount 는 초기값 20이 포함된 수
     * 예: 좋아요 23, 싫어요 21 → 100 + 100 × 2 / 44 = 104.5 → 105
     */
    public static int calculateScore(int likeCount, int dislikeCount) {
        return (int) Math.round(BASE_SCORE + 100.0 * (likeCount - dislikeCount) / (likeCount + dislikeCount));
    }
}
