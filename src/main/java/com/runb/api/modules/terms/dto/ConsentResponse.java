package com.runb.api.modules.terms.dto;

import com.runb.api.modules.terms.entity.MemberTerms;
import com.runb.api.modules.terms.entity.TermsType;

import java.time.OffsetDateTime;

// 저장된 동의 한 건
public record ConsentResponse(
        Long termsRevisionId,
        TermsType type,
        String version,
        OffsetDateTime agreedAt
) {
    public static ConsentResponse from(MemberTerms agreement) {
        return new ConsentResponse(
                agreement.getTermsRevision().getId(),
                agreement.getTermsRevision().getTerms().getType(),
                agreement.getTermsRevision().getVersion(),
                agreement.getAgreedAt()
        );
    }
}
