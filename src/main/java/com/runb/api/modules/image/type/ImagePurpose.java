package com.runb.api.modules.image.type;

import com.runb.api.exception.BadRequestException;
import java.util.Arrays;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.Getter;

/**
 * 이미지 업로드 용도 = S3 디렉터리
 * 키 규칙: {directory}/{uuid}.{ext} (예: review/6f1c2a9e-....jpg)
 * 값 목록은 팀에서 확정 전이라, 새 용도가 생기면 여기에 추가한다.
 */
@Getter
public enum ImagePurpose {

    REVIEW("review", "review"),                         // 후기 사진
    COURSE("course", "course"),                         // 코스 등록 사진
    COURSE_THUMBNAIL("course-thumbnail", "course/thumb"); // 코스 썸네일 (GpsCourseService 의 course/thumb/ 규칙)

    private final String value;     // 요청의 purpose 값
    private final String directory; // S3 디렉터리
    private final Pattern keyPattern;

    ImagePurpose(String value, String directory) {
        this.value = value;
        this.directory = directory;
        this.keyPattern = Pattern.compile(Pattern.quote(directory) + fileNameRegex());
    }

    // UUID v4 + 허용 확장자. 디렉터리 바로 아래 파일만 맞으므로 course 용도에 course/thumb/... 키는 통과하지 못한다.
    // enum 생성자에서는 static 필드를 읽을 수 없어서 메서드로 만든다.
    private static String fileNameRegex() {
        return "/[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}\\.("
                + Arrays.stream(ImageContentType.values())
                        .map(ImageContentType::getExtension)
                        .collect(Collectors.joining("|"))
                + ")";
    }

    /**
     * 요청의 purpose 문자열 -> enum. 정의되지 않은 값이면 400
     */
    public static ImagePurpose from(String value) {
        return Arrays.stream(values())
                .filter(purpose -> purpose.value.equals(value))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("INVALID_IMAGE_PURPOSE"));
    }

    /**
     * 새 S3 키 생성. 추측할 수 없게 UUID 를 쓰고 사용자 ID 는 넣지 않는다.
     */
    public String newKey(ImageContentType contentType) {
        return directory + "/" + UUID.randomUUID() + "." + contentType.getExtension();
    }

    /**
     * 이 용도로 발급된 형식의 키인지
     */
    public boolean matches(String imageKey) {
        return imageKey != null && keyPattern.matcher(imageKey).matches();
    }

}
