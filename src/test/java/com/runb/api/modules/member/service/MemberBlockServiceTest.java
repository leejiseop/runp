package com.runb.api.modules.member.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.member.dto.MemberBlockListResponse;
import com.runb.api.modules.member.dto.MemberBlockResponse;
import com.runb.api.modules.member.entity.MemberBlock;
import com.runb.api.modules.member.repository.MemberBlockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberBlockServiceTest {

    @Mock
    private MemberBlockRepository memberBlockRepository;

    private MemberBlockService memberBlockService;

    @BeforeEach
    void setUp() {
        memberBlockService = new MemberBlockService(memberBlockRepository);
    }

    // blockId 가 큰 것부터 (최근 차단한 순) n 개
    private List<MemberBlockResponse> blocks(long fromId, int n) {
        OffsetDateTime now = OffsetDateTime.now();
        return LongStream.range(0, n)
                .mapToObj(i -> new MemberBlockResponse(fromId - i, "달리는 치타", 3L, "망원 한강 코스", now, now))
                .toList();
    }

    @Test
    void 다음_페이지가_없으면_hasNext_는_false_이고_nextCursor_는_null() {
        when(memberBlockRepository.findBlocks(1L, Limit.of(3))).thenReturn(blocks(10, 2));

        MemberBlockListResponse response = memberBlockService.getBlocks(1L, null, 2);

        assertThat(response.blocks()).hasSize(2);
        assertThat(response.hasNext()).isFalse();
        assertThat(response.nextCursor()).isNull();
    }

    @Test
    void size_보다_하나_더_있으면_hasNext_이고_마지막_항목의_blockId_가_nextCursor() {
        // size + 1 개를 조회한다
        when(memberBlockRepository.findBlocks(1L, Limit.of(3))).thenReturn(blocks(10, 3));

        MemberBlockListResponse response = memberBlockService.getBlocks(1L, null, 2);

        assertThat(response.blocks()).extracting(MemberBlockResponse::blockId).containsExactly(10L, 9L);
        assertThat(response.hasNext()).isTrue();
        assertThat(response.nextCursor()).isEqualTo(9L);
    }

    @Test
    void cursor_가_있으면_그보다_오래된_차단을_조회한다() {
        when(memberBlockRepository.findBlocksBefore(1L, 9L, Limit.of(3))).thenReturn(blocks(8, 1));

        MemberBlockListResponse response = memberBlockService.getBlocks(1L, 9L, 2);

        assertThat(response.blocks()).extracting(MemberBlockResponse::blockId).containsExactly(8L);
        verify(memberBlockRepository, never()).findBlocks(anyLong(), any());
    }

    @Test
    void size_가_범위를_벗어나면_400() {
        assertThatThrownBy(() -> memberBlockService.getBlocks(1L, null, 0)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> memberBlockService.getBlocks(1L, null, MemberBlockService.MAX_PAGE_SIZE + 1))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void 차단을_해제하면_soft_delete_된다() {
        MemberBlock block = MemberBlock.builder().id(5L).build();
        when(memberBlockRepository.findByIdAndBlockerIdAndDeletedAtIsNull(5L, 1L)).thenReturn(Optional.of(block));

        memberBlockService.unblock(1L, 5L);

        assertThat(block.getDeletedAt()).isNotNull();
    }

    @Test
    void 내_차단이_아니거나_이미_해제했으면_404() {
        when(memberBlockRepository.findByIdAndBlockerIdAndDeletedAtIsNull(5L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> memberBlockService.unblock(1L, 5L))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("차단 내역을 찾을 수 없습니다.");
    }
}
