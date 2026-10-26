package com.runb.api.modules.image.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

/**
 * 더 이상 쓰지 않는 이미지를 S3 에서 지운다 (예: 후기 사진 교체·삭제)
 * 서버 IAM 사용자에게 s3:DeleteObject 권한이 필요하다
 */
@Slf4j
@Service
public class ImageDeleteService {

    private final S3Client s3Client;
    private final ImageUrlResolver imageUrlResolver;
    private final String bucket;

    public ImageDeleteService(
            S3Client s3Client,
            ImageUrlResolver imageUrlResolver,
            @Value("${aws.s3.bucket}") String bucket
    ) {
        this.s3Client = s3Client;
        this.imageUrlResolver = imageUrlResolver;
        this.bucket = bucket;
    }

    /**
     * DB 에 저장된 CDN 주소로 지운다 (커밋 후). 주소를 S3 키로 되돌려서 deleteAfterCommit 에 넘긴다
     * 우리 CDN 주소가 아니면 S3 에 없는 파일이라 아무것도 하지 않는다
     */
    public void deleteAfterCommitByUrl(String imageUrl) {
        imageUrlResolver.toKey(imageUrl).ifPresent(this::deleteAfterCommit);
    }

    /**
     * DB 변경이 커밋된 뒤에 지운다.
     * 먼저 지웠다가 트랜잭션이 롤백되면 DB 는 여전히 이 키를 가리키는데 파일만 없어지기 때문이다.
     * 트랜잭션 밖에서 부르면 바로 지운다.
     */
    public void deleteAfterCommit(String imageKey) {
        if (imageKey == null) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            delete(imageKey);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                delete(imageKey);
            }
        });
    }

    /**
     * DB 는 이미 바뀌었으므로 삭제에 실패해도 요청은 성공으로 두고 로그만 남긴다 (S3 에 파일이 남을 뿐)
     */
    private void delete(String imageKey) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(imageKey)
                    .build());
        } catch (SdkException e) {
            log.warn("S3 이미지 삭제 실패 key={}", imageKey, e);
        }
    }

}
