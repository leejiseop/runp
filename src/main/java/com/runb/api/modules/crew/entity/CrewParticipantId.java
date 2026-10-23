package com.runb.api.modules.crew.entity;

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
public class CrewParticipantId implements Serializable {

    @Column(name = "crew_id")
    private Long crewId;

    @Column(name = "member_id")
    private Long memberId;
}
