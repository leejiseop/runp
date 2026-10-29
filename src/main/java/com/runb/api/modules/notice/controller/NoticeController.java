package com.runb.api.modules.notice.controller;

import com.runb.api.modules.notice.dto.NoticeDetailResponse;
import com.runb.api.modules.notice.dto.NoticeListResponse;
import com.runb.api.modules.notice.service.NoticeService;
import com.runb.api.response.DataResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 공지사항 API (로그인 없이 조회 가능 - SecurityConfig 에서 permitAll)
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/notices")
public class NoticeController {

    private final NoticeService noticeService;

    /**
     * 공지 목록 조회 (최신순)
     * 요청: GET /api/notices?page=0&size=10
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": NoticeListResponse }
     * - 400: page 가 음수이거나 size 가 1~50 범위 밖
     */
    @GetMapping
    public DataResponse<NoticeListResponse> getNotices(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return DataResponse.of(noticeService.getNotices(page, size));
    }

    /**
     * 공지사항 상세 조회
     * 요청: GET /api/notices/{noticeId}
     * 응답: HTTP 200 + { "code": 200, "message": "OK", "data": NoticeDetailResponse }
     * - 404: 존재하지 않는 공지
     */
    @GetMapping("/{noticeId}")
    public DataResponse<NoticeDetailResponse> getNotice(@PathVariable Long noticeId) {
        return DataResponse.of(noticeService.getNotice(noticeId));
    }
}
