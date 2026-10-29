package com.runb.api.modules.notice.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.notice.dto.NoticeDetailResponse;
import com.runb.api.modules.notice.dto.NoticeListResponse;
import com.runb.api.modules.notice.dto.NoticeSummaryResponse;
import com.runb.api.modules.notice.repository.NoticeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 공지사항 조회 (목록, 상세)
 * 공지 등록은 관리자 기능인데 명세에 없어 DB 에 직접 넣는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NoticeService {

    // 한 페이지 최대 개수
    private static final int MAX_PAGE_SIZE = 50;

    // 최신순. 같은 시각이면 나중에 등록한(id 가 큰) 공지가 먼저
    private static final Sort LATEST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final NoticeRepository noticeRepository;

    public NoticeListResponse getNotices(int page, int size) {
        if (page < 0) {
            throw new BadRequestException("INVALID_PAGE");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("INVALID_PAGE_SIZE");
        }

        Pageable pageable = PageRequest.of(page, size, LATEST);
        return NoticeListResponse.from(
                noticeRepository.findByDeletedAtIsNull(pageable).map(NoticeSummaryResponse::from)
        );
    }

    public NoticeDetailResponse getNotice(Long noticeId) {
        return noticeRepository.findByIdAndDeletedAtIsNull(noticeId)
                .map(NoticeDetailResponse::from)
                .orElseThrow(() -> new NotFoundException("존재하지 않는 공지입니다."));
    }
}
