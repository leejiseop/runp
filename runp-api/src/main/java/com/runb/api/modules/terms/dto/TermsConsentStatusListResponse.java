package com.runb.api.modules.terms.dto;

import java.util.List;

public record TermsConsentStatusListResponse(
        List<TermsConsentStatusResponse> consents   // 약관별 동의 현황
) {
}
