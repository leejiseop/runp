package com.runb.api.modules.course.entity;

import com.runb.api.modules.tag.entity.Tag;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "course_tag")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CourseTag {

    @EmbeddedId
    private CourseTagId id;

    @MapsId("courseId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", columnDefinition = "INT UNSIGNED")
    private Course course;

    @MapsId("tagId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tag_id", columnDefinition = "INT UNSIGNED")
    private Tag tag;

    @Builder
    private CourseTag(Course course, Tag tag) {
        this.id = new CourseTagId(course.getId(), tag.getId());
        this.course = course;
        this.tag = tag;
    }
}
