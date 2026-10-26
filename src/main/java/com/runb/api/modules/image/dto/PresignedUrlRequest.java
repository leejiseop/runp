package com.runb.api.modules.image.dto;

import com.runb.api.modules.image.type.ImageContentType;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 이미지 업로드 URL 발급(POST /api/images/presigned-url) 요청 양식
 * purpose/contentType 값 목록 검사는 Service 에서 enum 으로 바꾸면서 한다 (정의되지 않은 값이면 400)
 */
public record PresignedUrlRequest(

        // 업로드 용도 = S3 디렉터리: review, course, course-thumbnail
        @NotBlank(message = "업로드 용도는 필수입니다.")
        String purpose,

        // image/jpeg 또는 image/png. S3 업로드 시 Content-Type 헤더와 같아야 한다
        @NotBlank(message = "파일 형식은 필수입니다.")
        String contentType,

        // 파일 크기(byte): 1 이상 5MB 이하. S3 업로드 시 본문 크기와 같아야 한다
        @NotNull(message = "파일 크기는 필수입니다.")
        @Positive(message = "INVALID_IMAGE_FILE_SIZE")
        @Max(value = ImageContentType.MAX_FILE_SIZE, message = "IMAGE_FILE_SIZE_EXCEEDED")
        Long fileSize
) {
}
