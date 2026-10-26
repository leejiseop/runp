package com.runb.api.modules.image.dto;

import java.time.OffsetDateTime;

/**
 * 이미지 업로드 URL 발급 응답
 * 프론트는 uploadUrl 로 S3 에 PUT 하고, 이후 각 도메인 API 에는 imageKey 만 넘긴다
 */
public record PresignedUrlResponse(
        String imageKey,            // S3 객체 키 (예: review/{uuid}.jpg)
        String uploadUrl,           // S3 업로드용 presigned URL
        OffsetDateTime expiresAt    // uploadUrl 만료일시 (+09:00)
) {
}
