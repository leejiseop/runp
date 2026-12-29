package com.runb.api.modules.image.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.runb.api.exception.BadRequestException;
import com.runb.api.modules.image.dto.PresignedUrlRequest;
import com.runb.api.modules.image.dto.PresignedUrlResponse;
import com.runb.api.modules.image.type.ImagePurpose;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * presigned URL 발급 확인
 * 서명은 로컬 계산이라 실제 S3 없이 가짜 키로 돌린다.
 */
class ImageUploadServiceTest {

    private static final String BUCKET = "runp-test-bucket";

    private final S3Presigner presigner = S3Presigner.builder()
            .region(Region.AP_NORTHEAST_2)
            .credentialsProvider(StaticCredentialsProvider.create(
                    AwsBasicCredentials.create("AKIATESTTESTTEST", "test-secret")))
            .build();

    private final ImageUploadService imageUploadService =
            new ImageUploadService(presigner, BUCKET, Duration.ofMinutes(5));

    @AfterEach
    void tearDown() {
        presigner.close();
    }

    @Test
    void 키는_용도_디렉터리_아래_UUID_파일명으로_발급된다() {
        PresignedUrlResponse response = imageUploadService.issuePresignedUrl(
                new PresignedUrlRequest("review", "image/jpeg", 1_048_576L));

        assertThat(ImagePurpose.REVIEW.matches(response.imageKey())).isTrue();
        assertThat(response.imageKey()).startsWith("review/").endsWith(".jpg");
    }

    @Test
    void 썸네일은_course_thumb_디렉터리에_png로_발급된다() {
        PresignedUrlResponse response = imageUploadService.issuePresignedUrl(
                new PresignedUrlRequest("course-thumbnail", "image/png", 2048L));

        assertThat(response.imageKey()).startsWith("course/thumb/").endsWith(".png");
        // 코스 사진(course/) 용도로는 통과하지 못해야 한다
        assertThat(ImagePurpose.COURSE.matches(response.imageKey())).isFalse();
    }

    @Test
    void 업로드_URL에_Content_Type과_Content_Length가_서명된다() {
        PresignedUrlResponse response = imageUploadService.issuePresignedUrl(
                new PresignedUrlRequest("review", "image/jpeg", 1_048_576L));

        assertThat(response.uploadUrl())
                .startsWith("https://" + BUCKET + ".s3.ap-northeast-2.amazonaws.com/" + response.imageKey())
                .contains("X-Amz-SignedHeaders=content-length%3Bcontent-type%3Bhost")
                .contains("X-Amz-Expires=300");
    }

    @Test
    void 만료일시는_5분_뒤_서울_시간으로_내려준다() {
        OffsetDateTime before = OffsetDateTime.now();

        PresignedUrlResponse response = imageUploadService.issuePresignedUrl(
                new PresignedUrlRequest("course", "image/png", 2048L));

        assertThat(response.expiresAt().getOffset()).isEqualTo(ZoneOffset.ofHours(9));
        assertThat(response.expiresAt())
                .isAfterOrEqualTo(before.plusMinutes(5).minusSeconds(1))
                .isBeforeOrEqualTo(OffsetDateTime.now().plusMinutes(5).plusSeconds(1));
    }

    @Test
    void 정의되지_않은_용도는_400() {
        assertThatThrownBy(() -> imageUploadService.issuePresignedUrl(
                new PresignedUrlRequest("profile", "image/jpeg", 1024L)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_IMAGE_PURPOSE");
    }

    @Test
    void 허용하지_않는_형식은_400() {
        assertThatThrownBy(() -> imageUploadService.issuePresignedUrl(
                new PresignedUrlRequest("review", "image/gif", 1024L)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("INVALID_IMAGE_CONTENT_TYPE");
    }

}
