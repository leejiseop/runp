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

    // 모임 러닝 기록은 항상 모임이 있다 (RunningRecordService 에서 보장)
    // TODO: GpsCourseService(parksy551188)가 방 기반으로 바뀌면 NOT NULL 마이그레이션 추가
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "crew_id")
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

    // 1km 미만으로 끝나 저장하지 않는 기록은 averagePaceSeconds, completionStatus 를 null 로 남긴다
    public void finish(OffsetDateTime endedAt, int elapsedSeconds, int distanceMeters,
                       Integer averagePaceSeconds, CompletionStatus completionStatus) {
        this.endedAt = endedAt;
        this.elapsedSeconds = elapsedSeconds;
        this.distanceMeters = distanceMeters;
        this.averagePaceSeconds = averagePaceSeconds;
        this.completionStatus = completionStatus;
    }
}
