package com.runb.api.modules.terms.dto;

import com.runb.api.modules.terms.entity.TermsRevision;
import com.runb.api.modules.terms.entity.TermsType;

// 약관 상세 (항상 최신 개정본)
public record TermsDetailResponse(
        Long termsRevisionId,   // 동의할 때 이 값을 보낸다
        TermsType type,
        String title,
        String version,
        String content,
        boolean mandatory
) {
    public static TermsDetailResponse from(TermsRevision revision) {
        return new TermsDetailResponse(
                revision.getId(),
                revision.getTerms().getType(),
                revision.getTerms().getTitle(),
                revision.getVersion(),
                revision.getContent(),
                revision.isMandatory()
        );
    }
}
