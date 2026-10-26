package com.runb.api.modules.image.service;

import com.runb.api.modules.image.dto.PresignedUrlRequest;
import com.runb.api.modules.image.dto.PresignedUrlResponse;
import com.runb.api.modules.image.type.ImageContentType;
import com.runb.api.modules.image.type.ImagePurpose;
import java.time.Duration;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * 이미지 업로드용 S3 presigned URL 발급
 * 이 API 는 이미지를 저장하지 않는다. 업로드 여부 확인은 각 도메인 API 가 저장 시점에 ImageKeyValidator 로 한다.
 */
@Service
public class ImageUploadService {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final S3Presigner s3Presigner;
    private final String bucket;
    private final Duration expiration;

    public ImageUploadService(
            S3Presigner s3Presigner,
            @Value("${aws.s3.bucket}") String bucket,
            @Value("${aws.s3.presigned-url-expiration}") Duration expiration
    ) {
        this.s3Presigner = s3Presigner;
        this.bucket = bucket;
        this.expiration = expiration;
    }

    /**
     * Content-Type 과 Content-Length 를 서명에 넣어서, 요청과 다른 형식·크기로 올리면 S3 가 거부하게 한다.
     * 키는 처음부터 {purpose}/{uuid}.{ext} 경로로 발급한다 (tmp 경로·복사 없음).
     */
    public PresignedUrlResponse issuePresignedUrl(PresignedUrlRequest request) {
        ImagePurpose purpose = ImagePurpose.from(request.purpose());
        ImageContentType contentType = ImageContentType.from(request.contentType());
        String imageKey = purpose.newKey(contentType);

        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(bucket)
                .key(imageKey)
                .contentType(contentType.getMimeType())
                .contentLength(request.fileSize())
                .build();

        PresignedPutObjectRequest presigned = s3Presigner.presignPutObject(
                PutObjectPresignRequest.builder()
                        .signatureDuration(expiration)
                        .putObjectRequest(putObjectRequest)
                        .build()
        );

        return new PresignedUrlResponse(
                imageKey,
                presigned.url().toString(),
                presigned.expiration().atZone(SEOUL).toOffsetDateTime()
        );
    }

}
