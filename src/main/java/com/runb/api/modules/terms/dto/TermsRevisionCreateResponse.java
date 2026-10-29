package com.runb.api.modules.terms.dto;

import com.runb.api.modules.terms.entity.TermsRevision;

public record TermsRevisionCreateResponse(
        Long termsRevisionId,
        Long termsId,
        String version,
        boolean mandatory
) {
    public static TermsRevisionCreateResponse from(TermsRevision revision) {
        return new TermsRevisionCreateResponse(
                revision.getId(),
                revision.getTerms().getId(),
                revision.getVersion(),
                revision.isMandatory()
        );
    }
}
