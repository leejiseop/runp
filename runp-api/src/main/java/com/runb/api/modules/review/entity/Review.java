package com.runb.api.modules.review.entity;

import com.runb.api.global.entity.BaseEntity;
import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.member.entity.Member;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "review")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class Review extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "review_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "course_id", nullable = false)
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "content", length = 100)
    private String content;

    // 사진 CDN 주소 (예: https://cdn.도메인/review/{uuid}.jpg). 사진이 없으면 null
    @Column(name = "image_url", length = 500, unique = true)
    private String imageUrl;

    public void updateContent(String content) {
        this.content = content;
    }

    // 사진 교체(새 주소) 또는 삭제(null)
    public void changeImage(String imageUrl) {
        this.imageUrl = imageUrl;
    }
}
