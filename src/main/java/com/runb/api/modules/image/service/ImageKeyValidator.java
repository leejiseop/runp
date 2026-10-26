package com.runb.api.modules.image.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ServerException;
import com.runb.api.modules.image.type.ImageContentType;
import com.runb.api.modules.image.type.ImagePurpose;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * 도메인 API(후기 작성·수정, 코스 등록 등)가 imageKey 를 저장하기 전에 쓰는 공통 검증
 * presigned URL 발급 API 는 업로드 완료 여부를 모르므로, 저장 시점에 여기서 확인한다.
 *
 * 다른 데이터에서 이미 쓰는 키인지는 각 도메인 Repository 로 확인한다 (예: existsByImageKey).
 * 키가 용도 디렉터리 안에서만 발급되므로, 같은 용도 안에서의 중복만 보면 된다.
 */
@Component
public class ImageKeyValidator {

    private final S3Client s3Client;
    private final String bucket;

    public ImageKeyValidator(S3Client s3Client, @Value("${aws.s3.bucket}") String bucket) {
        this.s3Client = s3Client;
        this.bucket = bucket;
    }

    /**
     * 1. 이 용도로 발급된 형식의 키인지 ({directory}/{uuid}.{ext})
     * 2. S3 에 실제로 올라가 있는지 (HeadObject)
     * 3. 실제 크기·형식이 허용 범위인지 (발급 요청의 fileSize 는 클라이언트 신고값이라 다시 확인)
     */
    public void validate(ImagePurpose purpose, String imageKey) {
        if (!purpose.matches(imageKey)) {
            throw new BadRequestException("INVALID_IMAGE_KEY");
        }

        HeadObjectResponse head = headObject(imageKey);

        Long size = head.contentLength();
        if (size == null || size <= 0 || size > ImageContentType.MAX_FILE_SIZE) {
            throw new BadRequestException("INVALID_IMAGE_FILE_SIZE");
        }

        // 확장자는 발급 때 contentType 으로 정했으므로, 실제 Content-Type 과 짝이 맞아야 한다
        String extension = imageKey.substring(imageKey.lastIndexOf('.') + 1);
        ImageContentType actualType = ImageContentType.from(head.contentType());
        if (!actualType.getExtension().equals(extension)) {
            throw new BadRequestException("INVALID_IMAGE_CONTENT_TYPE");
        }
    }

    private HeadObjectResponse headObject(String imageKey) {
        try {
            return s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(bucket)
                    .key(imageKey)
                    .build());
        } catch (NoSuchKeyException e) {
            throw new BadRequestException("IMAGE_NOT_UPLOADED");
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                throw new BadRequestException("IMAGE_NOT_UPLOADED");
            }
            // 403 은 대부분 IAM 권한 문제 (HeadObject 는 s3:GetObject 권한이 필요)
            throw new ServerException("IMAGE_STORAGE_ERROR");
        } catch (SdkException e) {
            throw new ServerException("IMAGE_STORAGE_ERROR");
        }
    }

}
