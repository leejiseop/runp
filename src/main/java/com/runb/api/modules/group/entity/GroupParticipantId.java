package com.runb.api.modules.group.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class GroupParticipantId implements Serializable {

    @Column(name = "group_id", columnDefinition = "INT UNSIGNED")
    private Long runGroupId;

    @Column(name = "user_id", columnDefinition = "INT UNSIGNED")
    private Long userId;
}
