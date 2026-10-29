package com.runb.api.modules.terms.dto;

import com.runb.api.modules.terms.entity.TermsRevision;
import com.runb.api.modules.terms.entity.TermsType;

public record TermsCreateResponse(
        Long termsId,
        Long termsRevisionId,   // 생성된 최초 개정본 ID
        TermsType type,
        String title,
        String version,
        boolean mandatory
) {
    public static TermsCreateResponse from(TermsRevision revision) {
        return new TermsCreateResponse(
                revision.getTerms().getId(),
                revision.getId(),
                revision.getTerms().getType(),
                revision.getTerms().getTitle(),
                revision.getVersion(),
                revision.isMandatory()
        );
    }
}
