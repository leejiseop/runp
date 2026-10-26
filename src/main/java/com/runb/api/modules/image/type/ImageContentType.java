package com.runb.api.modules.image.type;

import com.runb.api.exception.BadRequestException;
import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 업로드를 허용하는 이미지 형식
 * S3 키의 확장자도 여기서 정한다 (예: image/jpeg -> .jpg)
 */
@Getter
@RequiredArgsConstructor
public enum ImageContentType {

    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png");

    // 업로드 허용 최대 크기(byte). 5MB
    public static final long MAX_FILE_SIZE = 5L * 1024 * 1024;

    private final String mimeType;  // 요청/S3 Content-Type 값
    private final String extension; // S3 키 확장자

    /**
     * 요청의 contentType 문자열 -> enum. 허용하지 않는 형식이면 400
     */
    public static ImageContentType from(String mimeType) {
        return Arrays.stream(values())
                .filter(type -> type.mimeType.equals(mimeType))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("INVALID_IMAGE_CONTENT_TYPE"));
    }

}
