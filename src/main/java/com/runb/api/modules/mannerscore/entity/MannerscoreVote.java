package com.runb.api.modules.mannerscore.entity;

import com.runb.api.global.entity.BaseEntity;
import com.runb.api.modules.member.entity.Member;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "mannerscore_vote")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class MannerscoreVote extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "mannerscore_vote_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voter_id", nullable = false)
    private Member voter;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_id", nullable = false)
    private Member target;

    @Column(name = "is_like")
    private Boolean isLike;

    // 매너 점수에 반영되는 시각 (평가 시점 + 랜덤 1~2일, 이 시각 뒤 첫 새벽 4시 배치에서 반영). 익명성을 위해 바로 반영하지 않는다
    @Column(name = "applies_at", nullable = false)
    private OffsetDateTime appliesAt;
}
