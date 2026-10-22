package com.runb.api.modules.crew.entity;

import com.runb.api.modules.user.entity.User;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "CREW_PARTICIPANT")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CrewParticipant {

    @EmbeddedId
    private CrewParticipantId id;

    @MapsId("crewId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "crew_id", columnDefinition = "INT UNSIGNED")
    private Crew crew;

    @MapsId("userId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", columnDefinition = "INT UNSIGNED")
    private User user;

    @Column(name = "host_yn")
    private Boolean hostYn;

    @Column(name = "random_nickname", length = 30, nullable = false)
    private String randomNickname;

    @Column(name = "joined_at", nullable = false)
    private OffsetDateTime joinedAt;

    @Column(name = "cancled_at")
    private OffsetDateTime canceledAt;

    @Builder
    private CrewParticipant(Crew crew, User user, Boolean hostYn, String randomNickname, OffsetDateTime joinedAt, OffsetDateTime canceledAt) {
        this.id = new CrewParticipantId(crew.getId(), user.getId());
        this.crew = crew;
        this.user = user;
        this.hostYn = hostYn;
        this.randomNickname = randomNickname;
        this.joinedAt = joinedAt;
        this.canceledAt = canceledAt;
    }
}
