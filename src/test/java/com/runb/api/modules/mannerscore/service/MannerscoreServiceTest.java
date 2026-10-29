package com.runb.api.modules.mannerscore.service;

import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.mannerscore.dto.MyMannerscoreResponse;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MannerscoreServiceTest {

    @Mock
    private MannerscoreRepository mannerscoreRepository;

    @Mock
    private MemberRepository memberRepository;

    private MannerscoreService mannerscoreService;

    @BeforeEach
    void setUp() {
        mannerscoreService = new MannerscoreService(mannerscoreRepository, memberRepository);
    }

    @Test
    void 저장된_매너점수와_범위_0_200_을_돌려준다() {
        when(memberRepository.existsByIdAndDeletedAtIsNull(7L)).thenReturn(true);
        Mannerscore mannerscore = Mannerscore.builder().likeCount(25).dislikeCount(21).score(109).build();
        when(mannerscoreRepository.findByMemberId(7L)).thenReturn(Optional.of(mannerscore));

        MyMannerscoreResponse response = mannerscoreService.getMyMannerscore(7L);

        assertThat(response.score()).isEqualTo(109);
        assertThat(response.minScore()).isZero();
        assertThat(response.maxScore()).isEqualTo(200);
    }

    @Test
    void 매너점수_행이_없으면_기본_점수_100_을_돌려주고_새로_만들지_않는다() {
        when(memberRepository.existsByIdAndDeletedAtIsNull(7L)).thenReturn(true);
        when(mannerscoreRepository.findByMemberId(7L)).thenReturn(Optional.empty());

        MyMannerscoreResponse response = mannerscoreService.getMyMannerscore(7L);

        assertThat(response.score()).isEqualTo(Mannerscore.BASE_SCORE);
        verify(mannerscoreRepository, never()).save(any());
    }

    @Test
    void 탈퇴한_회원이면_404() {
        when(memberRepository.existsByIdAndDeletedAtIsNull(7L)).thenReturn(false);

        assertThatThrownBy(() -> mannerscoreService.getMyMannerscore(7L))
                .isInstanceOf(NotFoundException.class);
        verify(mannerscoreRepository, never()).findByMemberId(any());
    }
}
