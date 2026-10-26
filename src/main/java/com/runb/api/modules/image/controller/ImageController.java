package com.runb.api.modules.image.controller;

import com.runb.api.modules.image.dto.PresignedUrlRequest;
import com.runb.api.modules.image.dto.PresignedUrlResponse;
import com.runb.api.modules.image.service.ImageUploadService;
import com.runb.api.response.DataResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 이미지 업로드 API
 * 프론트는 이미지 업로드에 이 API 하나만 쓰고, 각 도메인 API(후기·코스 등)에는 imageKey 만 넘긴다
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/images")
public class ImageController {

    private final ImageUploadService imageUploadService;

    /**
     * 업로드 URL 발급
     * 요청: POST /api/images/presigned-url (본문: PresignedUrlRequest 모양의 JSON)
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": PresignedUrlResponse }
     */
    @PostMapping("/presigned-url")
    public ResponseEntity<DataResponse<PresignedUrlResponse>> issuePresignedUrl(
            @Valid @RequestBody PresignedUrlRequest request
    ) {
        // TODO: JWT 머지 후 로그인 회원 기준 발급 횟수 제한 추가 예정
        PresignedUrlResponse response = imageUploadService.issuePresignedUrl(request);
        return ResponseEntity.ok(DataResponse.of(response));
    }

}
