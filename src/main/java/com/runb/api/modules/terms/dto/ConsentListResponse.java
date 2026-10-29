package com.runb.api.modules.terms.dto;

import java.util.List;

public record ConsentListResponse(
        List<ConsentResponse> consents  // 저장된 동의 목록
) {
}
