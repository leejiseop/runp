package com.runb.api.modules.crew.entity;

import com.runb.api.modules.member.entity.Member;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "crew_participant")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CrewParticipant {

    @EmbeddedId
    private CrewParticipantId id;

    @MapsId("crewId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "crew_id")
    private Crew crew;

    @MapsId("memberId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id")
    private Member member;

    @Column(name = "is_host")
    private Boolean isHost;

    @Column(name = "random_nickname", length = 30, nullable = false)
    private String randomNickname;

    @Column(name = "joined_at", nullable = false)
    private OffsetDateTime joinedAt;

    @Column(name = "canceled_at")
    private OffsetDateTime canceledAt;

    @Builder
    private CrewParticipant(Crew crew, Member member, Boolean isHost, String randomNickname, OffsetDateTime joinedAt, OffsetDateTime canceledAt) {
        this.id = new CrewParticipantId(crew.getId(), member.getId());
        this.crew = crew;
        this.member = member;
        this.isHost = isHost;
        this.randomNickname = randomNickname;
        this.joinedAt = joinedAt;
        this.canceledAt = canceledAt;
    }

    public boolean isActive() {
        return canceledAt == null;
    }

    // 나갔다가 다시 참가: 기존 행을 다시 쓰고, 참가 시각을 지금으로 바꿔 맨 뒤 순서로 들어간다
    public void rejoin(String randomNickname, OffsetDateTime joinedAt) {
        this.randomNickname = randomNickname;
        this.joinedAt = joinedAt;
        this.canceledAt = null;
        this.isHost = false;
    }

    // 참가 취소. 방장이었으면 권한도 내려놓는다 (위임은 서비스에서)
    public void cancel(OffsetDateTime canceledAt) {
        this.canceledAt = canceledAt;
        this.isHost = false;
    }

    public void becomeHost() {
        this.isHost = true;
    }
}
