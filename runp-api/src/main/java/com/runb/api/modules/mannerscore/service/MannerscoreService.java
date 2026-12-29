package com.runb.api.modules.mannerscore.service;

import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.mannerscore.dto.MyMannerscoreResponse;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MannerscoreService {

    private final MannerscoreRepository mannerscoreRepository;
    private final MemberRepository memberRepository;

    /**
     * 내 매너점수 조회 (마이페이지)
     * 탈퇴한 회원은 404 — 탈퇴 직후 남은 access token(최대 30분)으로 조회하는 경우를 막는다.
     * 매너점수 행이 없으면(회원가입 때 만들기 전에 가입한 회원) 기본 점수 100 을 돌려준다. 조회라서 행을 새로 만들지는 않는다.
     */
    public MyMannerscoreResponse getMyMannerscore(Long memberId) {
        if (!memberRepository.existsByIdAndDeletedAtIsNull(memberId)) {
            throw new NotFoundException("회원을 찾을 수 없습니다.");
        }

        int score = mannerscoreRepository.findByMemberId(memberId)
                .map(Mannerscore::getScore)
                .orElse(Mannerscore.BASE_SCORE);
        return new MyMannerscoreResponse(score);
    }
}
