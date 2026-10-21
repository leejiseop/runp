package com.runb.api.modules.review.entity;

import com.runb.api.modules.tag.entity.Tag;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "REVIEW_TAG")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReviewTag {

    @EmbeddedId
    private ReviewTagId id;

    @MapsId("reviewId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "review_id", columnDefinition = "INT UNSIGNED")
    private Review review;

    @MapsId("tagId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tag_id", columnDefinition = "INT UNSIGNED")
    private Tag tag;

    @Builder
    private ReviewTag(Review review, Tag tag) {
        this.id = new ReviewTagId(review.getId(), tag.getId());
        this.review = review;
        this.tag = tag;
    }
}
