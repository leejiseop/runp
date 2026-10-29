package com.runb.api.modules.terms.dto;

import com.runb.api.modules.terms.entity.MemberTerms;
import com.runb.api.modules.terms.entity.TermsRevision;
import com.runb.api.modules.terms.entity.TermsType;

import java.time.OffsetDateTime;

// 내 약관 동의 내역의 한 줄 (약관 하나)
public record TermsConsentStatusResponse(
        TermsType type,
        String title,
        Long termsRevisionId,       // 최신 개정본 ID. 동의할 때 보내는 값
        String version,             // 최신 개정본 버전
        boolean mandatory,          // 최신 개정본이 필수 약관인지
        boolean agreed,             // 최신 개정본에 현재 동의 중인지
        String agreedVersion,       // 마지막으로 동의한 개정본 버전 (이전 버전일 수 있음). 동의한 적 없으면 null
        OffsetDateTime agreedAt,    // 마지막 동의일시. 동의한 적 없으면 null
        OffsetDateTime revokedAt    // 마지막 동의의 철회일시. 철회하지 않았으면 null
) {
    /**
     * @param latest        약관의 최신 개정본
     * @param agreed        최신 개정본에 철회하지 않은 동의가 있는지
     * @param lastAgreement 이 약관(모든 개정본)에 대한 마지막 동의. 없으면 null
     */
    public static TermsConsentStatusResponse of(TermsRevision latest, boolean agreed, MemberTerms lastAgreement) {
        return new TermsConsentStatusResponse(
                latest.getTerms().getType(),
                latest.getTerms().getTitle(),
                latest.getId(),
                latest.getVersion(),
                latest.isMandatory(),
                agreed,
                lastAgreement == null ? null : lastAgreement.getTermsRevision().getVersion(),
                lastAgreement == null ? null : lastAgreement.getAgreedAt(),
                lastAgreement == null ? null : lastAgreement.getRevokedAt()
        );
    }
}
