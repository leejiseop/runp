package com.runb.api.modules.image.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * S3 키 <-> CDN 주소 변환 확인
 */
class ImageUrlResolverTest {

    private static final String KEY = "review/6f1c2a9e-3b7d-4c1e-9a52-0d8e4f7b1c33.jpg";

    private final ImageUrlResolver resolver = new ImageUrlResolver("cdn.test");

    @Test
    void 키를_CDN_주소로_바꾼다() {
        assertThat(resolver.toUrl(KEY)).isEqualTo("https://cdn.test/" + KEY);
    }

    @Test
    void 키가_없으면_주소도_null() {
        assertThat(resolver.toUrl(null)).isNull();
    }

    @Test
    void CDN_주소를_다시_키로_되돌린다() {
        assertThat(resolver.toKey(resolver.toUrl(KEY))).hasValue(KEY);
    }

    @Test
    void 우리_CDN_주소가_아니면_키가_없다() {
        assertThat(resolver.toKey("https://picsum.photos/seed/runp-review-1/600/600")).isEmpty();
        // 도메인이 앞부분만 같은 다른 주소도 걸러낸다
        assertThat(resolver.toKey("https://cdn.test.evil.com/" + KEY)).isEmpty();
        assertThat(resolver.toKey("http://cdn.test/" + KEY)).isEmpty();
    }

    @Test
    void 주소가_없거나_도메인만_있으면_키가_없다() {
        assertThat(resolver.toKey(null)).isEmpty();
        assertThat(resolver.toKey("https://cdn.test/")).isEmpty();
    }

}
