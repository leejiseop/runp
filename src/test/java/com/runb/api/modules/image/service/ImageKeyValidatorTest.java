package com.runb.api.modules.image.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ServerException;
import com.runb.api.modules.image.type.ImageContentType;
import com.runb.api.modules.image.type.ImagePurpose;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * 도메인 저장 시점의 imageKey 공통 검증 확인 (S3 는 mock)
 */
class ImageKeyValidatorTest {

    private static final String REVIEW_KEY = "review/6f1c2a9e-3b7d-4c1e-9a52-0d8e4f7b1c33.jpg";

    private final S3Client s3Client = mock(S3Client.class);
    private final ImageKeyValidator validator = new ImageKeyValidator(s3Client, "runp-test-bucket");

    @Test
    void 올라간_파일의_크기와_형식이_맞으면_통과() {
        givenUploaded(1_048_576L, "image/jpeg");

        assertThatCode(() -> validator.validate(ImagePurpose.REVIEW, REVIEW_KEY)).doesNotThrowAnyException();
    }

    @Test
    void 다른_용도_디렉터리의_키는_S3를_보지_않고_400() {
        String courseKey = "course/6f1c2a9e-3b7d-4c1e-9a52-0d8e4f7b1c33.jpg";

        assertThatThrownBy(() -> validator.validate(ImagePurpose.REVIEW, courseKey))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_IMAGE_KEY");
        verify(s3Client, never()).headObject(any(HeadObjectRequest.class));
    }

    @Test
    void 발급_규칙과_다른_키는_400() {
        assertThatThrownBy(() -> validator.validate(ImagePurpose.REVIEW, "review/../course/a.jpg"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_IMAGE_KEY");
        assertThatThrownBy(() -> validator.validate(ImagePurpose.REVIEW, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_IMAGE_KEY");
    }

    @Test
    void 업로드되지_않은_키는_400() {
        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().statusCode(404).build());

        assertThatThrownBy(() -> validator.validate(ImagePurpose.REVIEW, REVIEW_KEY))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("IMAGE_NOT_UPLOADED");
    }

    @Test
    void 권한_오류는_500() {
        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenThrow(S3Exception.builder().statusCode(403).build());

        assertThatThrownBy(() -> validator.validate(ImagePurpose.REVIEW, REVIEW_KEY))
                .isInstanceOf(ServerException.class)
                .hasMessage("IMAGE_STORAGE_ERROR");
    }

    @Test
    void 실제_크기가_5MB를_넘으면_400() {
        givenUploaded(ImageContentType.MAX_FILE_SIZE + 1, "image/jpeg");

        assertThatThrownBy(() -> validator.validate(ImagePurpose.REVIEW, REVIEW_KEY))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_IMAGE_FILE_SIZE");
    }

    @Test
    void 확장자와_실제_형식이_다르면_400() {
        givenUploaded(1024L, "image/png");

        assertThatThrownBy(() -> validator.validate(ImagePurpose.REVIEW, REVIEW_KEY))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_IMAGE_CONTENT_TYPE");
    }

    private void givenUploaded(long size, String contentType) {
        when(s3Client.headObject(any(HeadObjectRequest.class)))
                .thenReturn(HeadObjectResponse.builder().contentLength(size).contentType(contentType).build());
    }

}
