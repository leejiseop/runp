package com.runb.api.modules.crew.entity;

import com.runb.api.global.entity.BaseEntity;
import com.runb.api.modules.course.entity.Course;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "crew")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class Crew extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "crew_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(name = "name")
    private String name;

    @Column(name = "start_at")
    private OffsetDateTime startAt;

    // 참가 가능한 최소 매너점수 (0~200, null 이면 제한 없음)
    @Column(name = "mannerscore_limit")
    private Integer mannerscoreLimit;

    // 목표 페이스 (1km 당 초)
    @Column(name = "goal_pace_seconds")
    private Integer goalPaceSeconds;

    @Column(name = "max_participants")
    private Integer maxParticipants;
}
