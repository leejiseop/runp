package com.runb.api.modules.course.entity;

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
public class CourseTagId implements Serializable {

    @Column(name = "course_id", columnDefinition = "INT UNSIGNED")
    private Long courseId;

    @Column(name = "tag_id", columnDefinition = "INT UNSIGNED")
    private Long tagId;
}
