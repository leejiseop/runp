package com.runb.api.modules.image.service;

import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * S3 키 <-> 화면에서 쓸 CDN 주소 변환
 * 도메인 API(후기·코스 등)는 imageKey 를 받아 CDN 주소로 바꿔 저장하고,
 * S3 에서 지울 때는 저장된 주소를 다시 키로 되돌린다. 두 변환이 같은 규칙을 쓰도록 한 곳에 둔다.
 */
@Component
public class ImageUrlResolver {

    // "https://{CDN 도메인}/" (application.yml 의 aws.cloudfront.domain)
    private final String urlPrefix;

    public ImageUrlResolver(@Value("${aws.cloudfront.domain}") String cloudFrontDomain) {
        this.urlPrefix = "https://" + cloudFrontDomain + "/";
    }

    /**
     * S3 키 -> CDN 주소. 키가 없으면(사진 선택 안함) null 그대로
     * 예: "review/abc.jpg" -> "https://cdn.도메인/review/abc.jpg"
     */
    public String toUrl(String imageKey) {
        if (imageKey == null) {
            return null;
        }
        return urlPrefix + imageKey;
    }

    /**
     * CDN 주소 -> S3 키
     * 우리 CDN 주소가 아니면(예: 로컬 시드 데이터의 외부 이미지) S3 에 없는 파일이라 empty
     */
    public Optional<String> toKey(String imageUrl) {
        if (imageUrl == null || !imageUrl.startsWith(urlPrefix) || imageUrl.length() == urlPrefix.length()) {
            return Optional.empty();
        }
        return Optional.of(imageUrl.substring(urlPrefix.length()));
    }

}
