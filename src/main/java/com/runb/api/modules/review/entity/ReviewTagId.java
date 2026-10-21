package com.runb.api.modules.review.entity;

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
public class ReviewTagId implements Serializable {

    @Column(name = "review_id", columnDefinition = "INT UNSIGNED")
    private Long reviewId;

    @Column(name = "tag_id", columnDefinition = "INT UNSIGNED")
    private Long tagId;
}
