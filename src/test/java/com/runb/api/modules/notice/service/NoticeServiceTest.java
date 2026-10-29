package com.runb.api.modules.notice.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.notice.dto.NoticeDetailResponse;
import com.runb.api.modules.notice.dto.NoticeListResponse;
import com.runb.api.modules.notice.dto.NoticeSummaryResponse;
import com.runb.api.modules.notice.entity.Notice;
import com.runb.api.modules.notice.repository.NoticeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class NoticeServiceTest {

    @Autowired
    private NoticeService noticeService;

    @Autowired
    private NoticeRepository noticeRepository;

    private Notice save(String title) {
        return noticeRepository.save(Notice.builder().title(title).content(title + " 본문").build());
    }

    @Test
    void 삭제되지_않은_공지를_최신순으로_돌려준다() {
        Notice first = save("첫 공지");
        Notice second = save("두 번째 공지");
        Notice deleted = save("삭제된 공지");
        deleted.delete();

        NoticeListResponse response = noticeService.getNotices(0, 10);

        assertThat(response.notices()).extracting(NoticeSummaryResponse::noticeId)
                .containsExactly(second.getId(), first.getId());
        assertThat(response.totalElements()).isEqualTo(2);
    }

    @Test
    void size_가_50을_넘으면_400() {
        assertThatThrownBy(() -> noticeService.getNotices(0, 51)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void 상세는_본문까지_돌려준다() {
        Notice notice = save("서비스 점검 안내");

        NoticeDetailResponse detail = noticeService.getNotice(notice.getId());

        assertThat(detail.title()).isEqualTo("서비스 점검 안내");
        assertThat(detail.content()).isEqualTo("서비스 점검 안내 본문");
    }

    @Test
    void 없거나_삭제된_공지는_404() {
        Notice deleted = save("삭제된 공지");
        deleted.delete();

        assertThatThrownBy(() -> noticeService.getNotice(deleted.getId())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> noticeService.getNotice(Long.MAX_VALUE)).isInstanceOf(NotFoundException.class);
    }
}
