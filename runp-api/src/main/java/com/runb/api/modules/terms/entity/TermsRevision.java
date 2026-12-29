package com.runb.api.modules.terms.entity;

import com.runb.api.global.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "terms_revision")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class TermsRevision extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "terms_revision_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "terms_id", nullable = false)
    private Terms terms;

    @Column(name = "version")
    private String version;

    @Column(name = "content", columnDefinition = "text")
    private String content;

    // 필수 여부는 개정본 단위. 같은 약관이라도 개정본마다 다를 수 있다.
    @Column(name = "is_mandatory")
    private Boolean isMandatory;

    /**
     * 동의 기록(member_terms)이 개정본을 가리키므로 만든 뒤에는 내용을 바꾸지 않는다.
     * 내용을 고치려면 새 개정본을 추가한다.
     */
    public static TermsRevision create(Terms terms, String version, String content, boolean mandatory) {
        return TermsRevision.builder()
                .terms(terms)
                .version(version)
                .content(content)
                .isMandatory(mandatory)
                .build();
    }

    public boolean isMandatory() {
        return Boolean.TRUE.equals(isMandatory);
    }
}
