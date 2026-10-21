package com.runb.api.modules.group.entity;

import com.runb.api.modules.user.entity.User;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "GROUP_PARTICIPANT")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GroupParticipant {

    @EmbeddedId
    private GroupParticipantId id;

    @MapsId("runGroupId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "group_id", columnDefinition = "INT UNSIGNED")
    private RunGroup runGroup;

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
    private GroupParticipant(RunGroup runGroup, User user, Boolean hostYn, String randomNickname, OffsetDateTime joinedAt, OffsetDateTime canceledAt) {
        this.id = new GroupParticipantId(runGroup.getId(), user.getId());
        this.runGroup = runGroup;
        this.user = user;
        this.hostYn = hostYn;
        this.randomNickname = randomNickname;
        this.joinedAt = joinedAt;
        this.canceledAt = canceledAt;
    }
}
