package com.runb.api.modules.crew.entity;

import com.runb.api.modules.member.entity.Member;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "CREW_COMMENT")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CrewComment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "comment_id")
    private Long commentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "crew_id", nullable = false)
    private Crew crew;

    @Column(name = "content", nullable = false, length = 100)
    private String content;

    @Builder
    private CrewComment(Member member, Crew crew, String content) {
        this.member = member;
        this.crew = crew;
        this.content = content;
    }

    public void updateContent(String content) {
        this.content = content;
    }

    public boolean isWrittenBy(Long memberId) {
        return member.getId().equals(memberId);
    }
}
