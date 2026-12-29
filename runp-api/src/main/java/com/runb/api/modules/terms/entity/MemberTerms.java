package com.runb.api.modules.terms.entity;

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
@Table(name = "member_terms")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class MemberTerms extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_terms_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "terms_revision_id", nullable = false)
    private TermsRevision termsRevision;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "agreed_at")
    private OffsetDateTime agreedAt;

    @Column(name = "revoked_at")
    private OffsetDateTime revokedAt;

    // 철회한 뒤 다시 동의하면 기존 행을 되살리지 않고 새 행을 만든다 (동의·철회 이력을 모두 남긴다).
    public static MemberTerms agree(Member member, TermsRevision termsRevision, OffsetDateTime agreedAt) {
        return MemberTerms.builder()
                .member(member)
                .termsRevision(termsRevision)
                .agreedAt(agreedAt)
                .build();
    }

    public boolean isActive() {
        return revokedAt == null;
    }

    // 동의 취소: 행을 지우지 않고 철회 시각만 남긴다 (증빙용 이력).
    public void revoke(OffsetDateTime revokedAt) {
        this.revokedAt = revokedAt;
    }
}
