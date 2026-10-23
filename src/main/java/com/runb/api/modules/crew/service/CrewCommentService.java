package com.runb.api.modules.crew.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.crew.dto.CrewCommentResponse;
import com.runb.api.modules.crew.dto.CrewCommentSliceResponse;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewComment;
import com.runb.api.modules.crew.repository.CrewCommentRepository;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CrewCommentService {

    private static final int MAX_CONTENT_LENGTH = 100;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;

    private final CrewCommentRepository crewCommentRepository;
    private final CrewRepository crewRepository;
    private final CrewParticipantRepository crewParticipantRepository;
    private final MemberRepository memberRepository;

    public CrewCommentSliceResponse getComments(Long crewId, Long memberId, Long cursor, Integer size) {
        validateParticipant(findCrew(crewId), memberId);

        int pageSize = (size == null || size <= 0) ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        long startCursor = (cursor == null) ? 0L : cursor;

        // 다음 페이지 여부를 알기 위해 한 건 더 조회
        List<CrewComment> comments = crewCommentRepository.findByCrew_IdAndCommentIdGreaterThanOrderByCommentIdAsc(
                crewId, startCursor, PageRequest.of(0, pageSize + 1));

        boolean hasNext = comments.size() > pageSize;
        List<CrewCommentResponse> content = comments.stream()
                .limit(pageSize)
                .map(CrewCommentResponse::from)
                .toList();
        Long nextCursor = content.isEmpty() ? null : content.getLast().commentId();

        return new CrewCommentSliceResponse(content, nextCursor, hasNext);
    }

    @Transactional
    public CrewCommentResponse createComment(Long crewId, Long memberId, String content) {
        Crew crew = findCrew(crewId);
        validateParticipant(crew, memberId);
        validateContent(content);

        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));

        CrewComment comment = CrewComment.builder()
                .crew(crew)
                .member(member)
                .content(content)
                .build();

        return CrewCommentResponse.from(crewCommentRepository.save(comment));
    }

    @Transactional
    public CrewCommentResponse updateComment(Long crewId, Long commentId, Long memberId, String content) {
        validateParticipant(findCrew(crewId), memberId);
        validateContent(content);

        CrewComment comment = findMyComment(crewId, commentId, memberId);
        comment.updateContent(content);

        return CrewCommentResponse.from(comment);
    }

    @Transactional
    public void deleteComment(Long crewId, Long commentId, Long memberId) {
        validateParticipant(findCrew(crewId), memberId);

        crewCommentRepository.delete(findMyComment(crewId, commentId, memberId));
    }

    private Crew findCrew(Long crewId) {
        return crewRepository.findById(crewId)
                .orElseThrow(() -> new NotFoundException("모임을 찾을 수 없습니다."));
    }

    private void validateParticipant(Crew crew, Long memberId) {
        if (!crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(crew.getId(), memberId)) {
            throw new ForbiddenException("모임 참가자만 이용할 수 있습니다.");
        }
    }

    private CrewComment findMyComment(Long crewId, Long commentId, Long memberId) {
        CrewComment comment = crewCommentRepository.findByCommentIdAndCrew_Id(commentId, crewId)
                .orElseThrow(() -> new NotFoundException("댓글을 찾을 수 없습니다."));

        if (!comment.isWrittenBy(memberId)) {
            throw new ForbiddenException("본인 댓글만 수정·삭제할 수 있습니다.");
        }
        return comment;
    }

    // 컨트롤러의 Bean Validation과 별개로 서비스에서도 한 번 더 확인
    private void validateContent(String content) {
        if (content == null || content.isBlank()) {
            throw new BadRequestException("댓글 내용을 입력해 주세요.");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new BadRequestException("댓글은 100자 이하로 입력해 주세요.");
        }
    }
}
