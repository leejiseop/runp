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
import com.runb.api.modules.inquiry.entity.Inquiry;
import com.runb.api.modules.inquiry.repository.InquiryRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.member.service.AdminValidator;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;

/**
 * 민원: 작성, 나의 민원 목록·상세, 관리자 답변
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InquiryService {

    // 한 페이지 최대 개수
    private static final int MAX_PAGE_SIZE = 50;

    // 최신순. 같은 시각이면 나중에 작성한(id 가 큰) 민원이 먼저
    private static final Sort LATEST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final InquiryRepository inquiryRepository;
    private final MemberRepository memberRepository;
    private final AdminValidator adminValidator;
    private final Clock clock;

    /**
     * 민원 작성. 작성 직후 상태는 PENDING
     */
    @Transactional
    public InquiryCreateResponse createInquiry(Long memberId, InquiryCreateRequest request) {
        Member member = memberRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));

        Inquiry inquiry = Inquiry.create(member, request.title().strip(), request.content().strip());
        // createdAt(Auditing)을 응답에 넣기 위해 바로 INSERT 한다.
        return InquiryCreateResponse.from(inquiryRepository.saveAndFlush(inquiry));
    }

    /**
     * 나의 민원 목록 (본인이 작성한 민원만, 최신순)
     */
    public InquiryListResponse getMyInquiries(Long memberId, int page, int size) {
        if (page < 0) {
            throw new BadRequestException("INVALID_PAGE");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("INVALID_PAGE_SIZE");
        }

        Pageable pageable = PageRequest.of(page, size, LATEST);
        return InquiryListResponse.from(
                inquiryRepository.findByMemberIdAndDeletedAtIsNull(memberId, pageable)
                        .map(InquirySummaryResponse::from)
        );
    }

    /**
     * 나의 민원 상세. 남이 작성한 민원이면 403
     */
    public InquiryDetailResponse getMyInquiry(Long memberId, Long inquiryId) {
        Inquiry inquiry = findInquiry(inquiryId);
        if (!inquiry.isWrittenBy(memberId)) {
            throw new ForbiddenException("본인이 작성한 민원만 조회할 수 있습니다.");
        }
        return InquiryDetailResponse.from(inquiry);
    }

    /**
     * 관리자 답변 저장. 이미 답변이 있으면 덮어쓰고(답변 수정), 상태를 ANSWERED 로 바꾼다.
     * 관리자가 아니면 403
     */
    @Transactional
    public InquiryAnswerResponse answerInquiry(Long adminId, Long inquiryId, InquiryAnswerRequest request) {
        adminValidator.validateAdmin(adminId);
        Inquiry inquiry = findInquiry(inquiryId);
        inquiry.answer(request.answer().strip(), OffsetDateTime.now(clock));
        return InquiryAnswerResponse.from(inquiry);
    }

    private Inquiry findInquiry(Long inquiryId) {
        return inquiryRepository.findByIdAndDeletedAtIsNull(inquiryId)
                .orElseThrow(() -> new NotFoundException("존재하지 않는 민원입니다."));
    }
}
