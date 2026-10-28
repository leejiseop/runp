package com.runb.api.modules.member.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.member.dto.MemberBlockListResponse;
import com.runb.api.modules.member.dto.MemberBlockResponse;
import com.runb.api.modules.member.entity.MemberBlock;
import com.runb.api.modules.member.repository.MemberBlockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 차단 목록 조회 · 차단 해제 (차단하기는 모임 화면 API 와 함께 추가 예정) */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberBlockService {

    public static final int MAX_PAGE_SIZE = 20;

    private final MemberBlockRepository memberBlockRepository;

    /**
     * 내가 차단한 러너 목록 (최근 차단한 순, cursor 방식)
     * hasNext 를 알기 위해 size + 1 개를 조회하고, 넘치면 마지막 하나를 버린다 (후기 목록과 같은 방식)
     * @param cursor  이전 응답의 nextCursor. null 이면 첫 페이지
     */
    public MemberBlockListResponse getBlocks(Long memberId, Long cursor, int size) {
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("한 번에 1~" + MAX_PAGE_SIZE + "개까지 조회할 수 있습니다.");
        }

        Limit limit = Limit.of(size + 1);
        List<MemberBlockResponse> blocks = cursor == null
                ? memberBlockRepository.findBlocks(memberId, limit)
                : memberBlockRepository.findBlocksBefore(memberId, cursor, limit);

        boolean hasNext = blocks.size() > size;
        List<MemberBlockResponse> page = hasNext ? blocks.subList(0, size) : blocks;
        Long nextCursor = hasNext ? page.getLast().blockId() : null;
        return new MemberBlockListResponse(page, hasNext, nextCursor);
    }

    /**
     * 차단 해제 (soft delete). 다시 차단하면 새 행이 생긴다 (unique 인덱스는 해제하지 않은 행만 본다)
     * 남이 한 차단이거나 이미 해제했으면 404 — 다른 회원의 차단 내역이 있는지 알려주지 않는다.
     */
    @Transactional
    public void unblock(Long memberId, Long blockId) {
        MemberBlock block = memberBlockRepository.findByIdAndBlockerIdAndDeletedAtIsNull(blockId, memberId)
                .orElseThrow(() -> new NotFoundException("차단 내역을 찾을 수 없습니다."));
        block.delete();
    }
}
