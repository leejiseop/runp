package com.runb.api.modules.crew.service;

import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.crew.dto.CrewCommentResponse;
import com.runb.api.modules.crew.dto.CrewCommentSliceResponse;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewComment;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.entity.CrewParticipantId;
import com.runb.api.modules.crew.repository.CrewCommentRepository;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CrewCommentService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;
    // 참가자 행이 없는 작성자(데이터 이상)의 닉네임
    static final String UNKNOWN_NICKNAME = "알 수 없는 러너";
    private static final Author UNKNOWN_AUTHOR = new Author(UNKNOWN_NICKNAME, false);

    private final CrewCommentRepository crewCommentRepository;
    private final CrewRepository crewRepository;
    private final CrewParticipantRepository crewParticipantRepository;
    private final MemberRepository memberRepository;

    public CrewCommentSliceResponse getComments(Long crewId, Long memberId, Long cursor, Integer size) {
        validateParticipant(findCrew(crewId), memberId);

        int pageSize = (size == null || size <= 0) ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        long startCursor = (cursor == null) ? 0L : cursor;

        // 다음 페이지 여부를 알기 위해 한 건 더 조회
        List<CrewComment> comments = crewCommentRepository.findByCrew_IdAndIdGreaterThanAndDeletedAtIsNullOrderByIdAsc(
                crewId, startCursor, PageRequest.of(0, pageSize + 1));

        boolean hasNext = comments.size() > pageSize;
        List<CrewComment> page = comments.stream().limit(pageSize).toList();

        // 댓글마다 조회하지 않고 이 페이지 작성자들의 닉네임·방장 여부를 한 번에 가져온다
        Map<Long, Author> authors = findAuthors(crewId, page);
        List<CrewCommentResponse> content = page.stream()
                .map(comment -> {
                    Author author = authors.getOrDefault(comment.getMember().getId(), UNKNOWN_AUTHOR);
                    return CrewCommentResponse.from(comment, author.nickname(), author.isHost(), memberId);
                })
                .toList();
        Long nextCursor = content.isEmpty() ? null : content.getLast().commentId();

        return new CrewCommentSliceResponse(content, nextCursor, hasNext);
    }

    @Transactional
    public CrewCommentResponse createComment(Long crewId, Long memberId, String content) {
        Crew crew = findCrew(crewId);
        CrewParticipant participant = findActiveParticipant(crew, memberId);

        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));

        CrewComment comment = CrewComment.builder()
                .crew(crew)
                .member(member)
                .content(content)
                .build();

        return CrewCommentResponse.from(
                crewCommentRepository.save(comment), participant.getRandomNickname(), isHost(participant), memberId);
    }

    @Transactional
    public CrewCommentResponse updateComment(Long crewId, Long commentId, Long memberId, String content) {
        CrewParticipant participant = findActiveParticipant(findCrew(crewId), memberId);

        CrewComment comment = findMyComment(crewId, commentId, memberId);
        comment.updateContent(content);

        return CrewCommentResponse.from(comment, participant.getRandomNickname(), isHost(participant), memberId);
    }

    // soft delete: 행은 남기고 삭제 시각만 기록한다 (변경 감지로 UPDATE). 이후 조회·수정·삭제에서 제외된다
    @Transactional
    public void deleteComment(Long crewId, Long commentId, Long memberId) {
        validateParticipant(findCrew(crewId), memberId);

        findMyComment(crewId, commentId, memberId).delete();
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

    // 참가 확인과 닉네임 조회를 한 번에 한다 (작성·수정은 작성자 = 나)
    private CrewParticipant findActiveParticipant(Crew crew, Long memberId) {
        return crewParticipantRepository.findById(new CrewParticipantId(crew.getId(), memberId))
                .filter(participant -> participant.getCanceledAt() == null)
                .orElseThrow(() -> new ForbiddenException("모임 참가자만 이용할 수 있습니다."));
    }

    // 참가를 취소한 사람의 옛 댓글도 닉네임·방장 여부 그대로 보여준다
    private Map<Long, Author> findAuthors(Long crewId, List<CrewComment> comments) {
        if (comments.isEmpty()) {
            return Map.of();
        }
        Set<Long> authorIds = comments.stream()
                .map(comment -> comment.getMember().getId())
                .collect(Collectors.toSet());
        return crewParticipantRepository.findById_CrewIdAndId_MemberIdIn(crewId, authorIds).stream()
                .collect(Collectors.toMap(
                        p -> p.getId().getMemberId(),
                        p -> new Author(p.getRandomNickname(), isHost(p))));
    }

    // is_host 컬럼은 null 일 수 있어서 true 일 때만 방장으로 본다
    private static boolean isHost(CrewParticipant participant) {
        return Boolean.TRUE.equals(participant.getIsHost());
    }

    // 댓글 작성자 표시 정보 (모임 랜덤 닉네임 + 방장 여부)
    private record Author(String nickname, boolean isHost) {
    }

    private CrewComment findMyComment(Long crewId, Long commentId, Long memberId) {
        CrewComment comment = crewCommentRepository.findByIdAndCrew_IdAndDeletedAtIsNull(commentId, crewId)
                .orElseThrow(() -> new NotFoundException("댓글을 찾을 수 없습니다."));

        if (!comment.isWrittenBy(memberId)) {
            throw new ForbiddenException("본인 댓글만 수정·삭제할 수 있습니다.");
        }
        return comment;
    }
}
