-- ============================================================
-- 후기 사진: 한 사진(S3 키)을 여러 후기에서 쓰지 못하게 막는다
-- 후기 API 명세: 다른 후기에서 이미 쓰는 키면 400. 키는 CDN 주소로 바꿔 image_url 에 저장하므로 image_url 에 unique 를 건다.
-- Service 의 사전 검사(existsByImageUrl)를 동시 요청이 함께 통과해도 DB 에서 한 번 더 막힌다.
-- ============================================================
ALTER TABLE review ADD CONSTRAINT uk_review_image_url UNIQUE (image_url);
