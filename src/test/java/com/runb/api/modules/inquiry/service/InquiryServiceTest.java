package com.runb.api.modules.inquiry.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.inquiry.dto.InquiryAnswerRequest;
import com.runb.api.modules.inquiry.dto.InquiryAnswerResponse;
import com.runb.api.modules.inquiry.dto.InquiryCreateRequest;
import com.runb.api.modules.inquiry.dto.InquiryCreateResponse;
import com.runb.api.modules.inquiry.dto.InquiryDetailResponse;
import com.runb.api.modules.inquiry.dto.InquiryListResponse;
import com.runb.api.modules.inquiry.dto.InquirySummaryResponse;
import com.runb.api.modules.inquiry.entity.InquiryStatus;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.member.service.AdminValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;

/**
 * InquiryService(민원 작성·나의 민원 목록·상세·관리자 답변)가 실제 DB에서 잘 동작하는지 확인
 * 테스트 데이터는 @BeforeEach 에서 만들고, @Transactional 덕분에 테스트가 끝나면 롤백된다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class InquiryServiceTest {

    @Autowired
    private InquiryService inquiryService;

    @Autowired
    private MemberRepository memberRepository;

    // 관리자 id 는 설정(admin.member-ids)에서 읽는데 테스트 회원 id 는 미리 알 수 없어서 mock 으로 바꾼다.
    @MockitoBean
    private AdminValidator adminValidator;

    private Member writer;
    private Member other;
    private Member admin;

    @BeforeEach
    void setUp() {
        writer = memberRepository.save(member("inquiry_writer"));
        other = memberRepository.save(member("inquiry_other"));
        admin = memberRepository.save(member("inquiry_admin"));
        doThrow(new ForbiddenException("관리자 권한이 없습니다.")).when(adminValidator).validateAdmin(writer.getId());
    }

    private static Member member(String loginId) {
        return Member.builder()
                .loginId(loginId)
                .password("encoded")
                .email(loginId + "@test.com")
                .phone("01012345678")
                .build();
    }

    private InquiryCreateResponse create(Member member, String title) {
        return inquiryService.createInquiry(member.getId(), new InquiryCreateRequest(title, "내용입니다."));
    }

    @Test
    void 작성하면_PENDING_상태와_작성일시를_돌려준다() {
        InquiryCreateResponse response = create(writer, "코스 등록이 안 됩니다");

        assertThat(response.inquiryId()).isNotNull();
        assertThat(response.status()).isEqualTo(InquiryStatus.PENDING);
        assertThat(response.createdAt()).isNotNull();
    }

    @Test
    void 나의_민원_목록은_내가_쓴_민원만_최신순으로_돌려준다() {
        Long first = create(writer, "첫 번째").inquiryId();
        Long second = create(writer, "두 번째").inquiryId();
        create(other, "남의 민원");

        InquiryListResponse response = inquiryService.getMyInquiries(writer.getId(), 0, 10);

        assertThat(response.inquiries()).extracting(InquirySummaryResponse::inquiryId).containsExactly(second, first);
        assertThat(response.totalElements()).isEqualTo(2);
        assertThat(response.totalPages()).isEqualTo(1);
    }

    @Test
    void 목록은_page_size_로_나눠서_돌려준다() {
        create(writer, "1");
        create(writer, "2");
        create(writer, "3");

        InquiryListResponse response = inquiryService.getMyInquiries(writer.getId(), 1, 2);

        assertThat(response.inquiries()).hasSize(1);
        assertThat(response.page()).isEqualTo(1);
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.totalElements()).isEqualTo(3);
        assertThat(response.totalPages()).isEqualTo(2);
    }

    @Test
    void page_가_음수이거나_size_가_범위_밖이면_400() {
        assertThatThrownBy(() -> inquiryService.getMyInquiries(writer.getId(), -1, 10))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> inquiryService.getMyInquiries(writer.getId(), 0, 0))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> inquiryService.getMyInquiries(writer.getId(), 0, 51))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void 답변_전_상세는_answer_와_answeredAt_이_null() {
        Long inquiryId = create(writer, "제목").inquiryId();

        InquiryDetailResponse detail = inquiryService.getMyInquiry(writer.getId(), inquiryId);

        assertThat(detail.title()).isEqualTo("제목");
        assertThat(detail.status()).isEqualTo(InquiryStatus.PENDING);
        assertThat(detail.answer()).isNull();
        assertThat(detail.answeredAt()).isNull();
    }

    @Test
    void 남의_민원을_상세_조회하면_403() {
        Long inquiryId = create(writer, "제목").inquiryId();

        assertThatThrownBy(() -> inquiryService.getMyInquiry(other.getId(), inquiryId))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void 없는_민원을_상세_조회하면_404() {
        assertThatThrownBy(() -> inquiryService.getMyInquiry(writer.getId(), Long.MAX_VALUE))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void 답변하면_ANSWERED_가_되고_작성자가_상세에서_답변을_본다() {
        Long inquiryId = create(writer, "제목").inquiryId();

        InquiryAnswerResponse response = inquiryService.answerInquiry(admin.getId(), inquiryId, new InquiryAnswerRequest("확인했습니다."));

        assertThat(response.status()).isEqualTo(InquiryStatus.ANSWERED);
        InquiryDetailResponse detail = inquiryService.getMyInquiry(writer.getId(), inquiryId);
        assertThat(detail.answer()).isEqualTo("확인했습니다.");
        assertThat(detail.answeredAt()).isNotNull();
    }

    @Test
    void 이미_답변이_있으면_덮어쓴다() {
        Long inquiryId = create(writer, "제목").inquiryId();
        inquiryService.answerInquiry(admin.getId(), inquiryId, new InquiryAnswerRequest("첫 답변"));

        InquiryAnswerResponse response = inquiryService.answerInquiry(admin.getId(), inquiryId, new InquiryAnswerRequest("수정한 답변"));

        assertThat(response.answer()).isEqualTo("수정한 답변");
        assertThat(inquiryService.getMyInquiry(writer.getId(), inquiryId).answer()).isEqualTo("수정한 답변");
    }

    @Test
    void 관리자가_아니면_답변할_수_없다_403() {
        Long inquiryId = create(writer, "제목").inquiryId();

        assertThatThrownBy(() -> inquiryService.answerInquiry(writer.getId(), inquiryId, new InquiryAnswerRequest("답변")))
                .isInstanceOf(ForbiddenException.class);
        assertThat(inquiryService.getMyInquiry(writer.getId(), inquiryId).status()).isEqualTo(InquiryStatus.PENDING);
    }

    @Test
    void 없는_민원에_답변하면_404() {
        assertThatThrownBy(() -> inquiryService.answerInquiry(admin.getId(), Long.MAX_VALUE, new InquiryAnswerRequest("답변")))
                .isInstanceOf(NotFoundException.class);
    }
}
