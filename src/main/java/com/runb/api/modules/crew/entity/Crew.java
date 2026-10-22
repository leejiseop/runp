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
@Table(name = "CREW")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class Crew extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "crew_id", columnDefinition = "INT UNSIGNED")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false, columnDefinition = "INT UNSIGNED")
    private Course course;

    @Column(name = "name")
    private String name;

    @Column(name = "date")
    private OffsetDateTime crewDate;

    @Column(name = "mannerscore_limit")
    private String mannerscoreLimit;

    @Column(name = "goal_pace")
    private String goalPace;

    @Column(name = "nickname_list")
    private String nicknameList;

    @Column(name = "max_participants")
    private int maxParticipant;
}
