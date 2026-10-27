package com.runb.api.modules.image.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

/**
 * 저장된 CDN 주소로 S3 이미지를 지우는지 확인 (S3 는 mock)
 * 트랜잭션 밖에서 부르므로 커밋을 기다리지 않고 바로 지운다
 */
class ImageDeleteServiceTest {

    private static final String BUCKET = "runp-test-bucket";
    private static final String KEY = "review/6f1c2a9e-3b7d-4c1e-9a52-0d8e4f7b1c33.jpg";

    private final S3Client s3Client = mock(S3Client.class);
    private final ImageDeleteService service =
            new ImageDeleteService(s3Client, new ImageUrlResolver("cdn.test"), BUCKET);

    @Test
    void CDN_주소를_키로_되돌려서_지운다() {
        service.deleteAfterCommitByUrl("https://cdn.test/" + KEY);

        ArgumentCaptor<DeleteObjectRequest> captor = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(s3Client).deleteObject(captor.capture());
        assertThat(captor.getValue().bucket()).isEqualTo(BUCKET);
        assertThat(captor.getValue().key()).isEqualTo(KEY);
    }

    @Test
    void 우리_CDN_주소가_아니면_지우지_않는다() {
        service.deleteAfterCommitByUrl("https://picsum.photos/seed/runp-review-1/600/600");
        service.deleteAfterCommitByUrl(null);

        verify(s3Client, never()).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void S3_삭제에_실패해도_예외를_던지지_않는다() {
        when(s3Client.deleteObject(any(DeleteObjectRequest.class)))
                .thenThrow(SdkClientException.create("connection refused"));

        assertThatCode(() -> service.deleteAfterCommitByUrl("https://cdn.test/" + KEY))
                .doesNotThrowAnyException();
    }

}
