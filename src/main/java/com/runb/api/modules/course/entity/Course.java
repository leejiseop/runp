package com.runb.api.modules.course.entity;

import com.runb.api.global.entity.BaseEntity;
import com.runb.api.modules.location.entity.Location;
import com.runb.api.modules.member.entity.Member;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Point;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "COURSE")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class Course extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "course_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "location_id", nullable = false)
    private Location location;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "location_id2")
    private Location location2;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "course_name", length = 30, nullable = false)
    private String name;

    @Column(name = "description", length = 100)
    private String description;

    @Column(name = "photo_url", length = 500)
    private String photoUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", length = 10, nullable = false)
    private SourceType sourceType;

    @Enumerated(EnumType.STRING)
    @Column(name = "course_type", length = 15, nullable = false)
    private CourseType courseType;

    @Column(name = "distance_m", nullable = false)
    private Integer distanceM;

    @Builder.Default
    @Column(name = "completion_count", nullable = false)
    private Integer completionCount = 0;

    @Column(name = "path", nullable = false, columnDefinition = "geometry(LineString, 4326)")
    private LineString path;

    @Column(name = "start_point", nullable = false, columnDefinition = "geometry(Point, 4326)")
    private Point startPoint;

    @Column(name = "end_point", nullable = false, columnDefinition = "geometry(Point, 4326)")
    private Point endPoint;

    @Column(name = "course_thumbnail", length = 500, nullable = false)
    private String thumbnail;

    @Builder.Default
    @Column(name = "like_count", nullable = false)
    private Integer likeCount = 0;

    @Builder.Default
    @Column(name = "review_count", nullable = false)
    private Integer reviewCount = 0;


}



