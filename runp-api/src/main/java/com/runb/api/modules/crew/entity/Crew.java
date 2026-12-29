package com.runb.api.modules.crew.entity;

import com.runb.api.global.entity.BaseEntity;
import com.runb.api.modules.course.entity.Course;
import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.locationtech.jts.geom.Point;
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

    // 이 모임에서 쓰는 랜덤 닉네임 목록 (첫 번째 값은 방장 닉네임)
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "nickname_list", columnDefinition = "varchar(30)[]")
    private List<String> nicknameList;

    // 참가확정시간(분). 기본 30분 (DB 기본값과 같음)
    @Builder.Default
    @Column(name = "confirm_minute", nullable = false)
    private Integer confirmMinute = 30;

    // 모임 출발지·도착지 (순환 코스는 둘이 같은 위치)
    @Column(name = "start_point", nullable = false, columnDefinition = "geometry(Point, 4326)")
    private Point startPoint;

    @Column(name = "end_point", nullable = false, columnDefinition = "geometry(Point, 4326)")
    private Point endPoint;

    // 방장이 대기화면에서 참가확정시간을 바꾼다 (값·시점 검사는 CrewService 에서)
    public void changeConfirmMinute(int confirmMinute) {
        this.confirmMinute = confirmMinute;
    }
}
