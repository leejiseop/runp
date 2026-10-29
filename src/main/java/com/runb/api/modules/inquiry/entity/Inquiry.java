package com.runb.api.modules.inquiry.entity;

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
@Table(name = "inquiry")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class Inquiry extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "inquiry_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "title")
    private String title;

    @Column(name = "content", columnDefinition = "text")
    private String content;

    @Column(name = "type")
    private String type;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20)
    private InquiryStatus status;

    @Column(name = "answer", columnDefinition = "text")
    private String answer;

    @Column(name = "answered_at")
    private OffsetDateTime answeredAt;

    // 작성 직후는 항상 PENDING
    public static Inquiry create(Member member, String title, String content) {
        return Inquiry.builder()
                .member(member)
                .title(title)
                .content(content)
                .status(InquiryStatus.PENDING)
                .build();
    }

    public boolean isWrittenBy(Long memberId) {
        return member.getId().equals(memberId);
    }

    // 민원 1건에 답변은 하나. 이미 답변이 있으면 덮어쓴다(답변 수정).
    public void answer(String answer, OffsetDateTime answeredAt) {
        this.answer = answer;
        this.answeredAt = answeredAt;
        this.status = InquiryStatus.ANSWERED;
    }
}
