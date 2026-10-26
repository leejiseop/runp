package com.runb.api.modules.running.entity;

import com.runb.api.global.entity.BaseEntity;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.member.entity.Member;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "running_record")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class RunningRecord extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "running_record_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    // 혼자 뛰어도 모임을 만들기 때문에 모든 러닝 기록은 모임에 속한다
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "crew_id", nullable = false)
    private Crew crew;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @Column(name = "paused_at")
    private OffsetDateTime pausedAt;

    @Column(name = "started_at")
    private OffsetDateTime startedAt;

    @Column(name = "ended_at")
    private OffsetDateTime endedAt;

    @Column(name = "elapsed_seconds", nullable = false)
    private Integer elapsedSeconds;

    @Enumerated(EnumType.STRING)
    @Column(name = "completion_status", length = 20)
    private CompletionStatus completionStatus;

    @Column(name = "distance_meters")
    private Integer distanceMeters;

    @Column(name = "average_pace_seconds")
    private Integer averagePaceSeconds;

    public boolean isFinished() {
        return endedAt != null;
    }

    public void finish(OffsetDateTime endedAt, int elapsedSeconds, int distanceMeters,
                       int averagePaceSeconds, CompletionStatus completionStatus) {
        this.endedAt = endedAt;
        this.elapsedSeconds = elapsedSeconds;
        this.distanceMeters = distanceMeters;
        this.averagePaceSeconds = averagePaceSeconds;
        this.completionStatus = completionStatus;
    }
}
