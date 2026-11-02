package com.runb.api.modules.auth.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.auth.oauth.OAuthUserInfo;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.entity.MemberSocialAccount;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.member.repository.MemberSocialAccountRepository;
import com.runb.api.modules.member.service.MemberService;
import com.runb.api.modules.terms.entity.TermsType;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 소셜 로그인한 사람을 회원으로 바꾼다 (제공사와 상관없이 같다).
 * 1. 이 소셜 계정이 연동된 회원이 있으면 그 회원
 * 2. 없으면 같은 이메일로 가입한 회원에 연동 (제공사가 이메일 주인임을 확인한 경우만)
 * 3. 그것도 없으면 새로 가입 (약관 동의가 있어야 한다)
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OAuthAccountService {

    private final MemberSocialAccountRepository memberSocialAccountRepository;
    private final MemberRepository memberRepository;
    private final MemberService memberService;

    /**
     * @param agreedTerms 가입할 때만 보내는 약관 동의. null 이면 가입하지 않고 404
     */
    @Transactional
    public Member findOrSignup(OAuthUserInfo userInfo, List<TermsType> agreedTerms) {
        Optional<Member> linked = memberSocialAccountRepository
                .findByProviderAndProviderIdAndDeletedAtIsNull(userInfo.provider(), userInfo.providerId())
                // 연동의 member 는 지연 로딩 프록시라 트랜잭션 밖(토큰 발급)에서 읽을 수 없어 id 로 다시 조회한다.
                .flatMap(account -> memberRepository.findByIdAndDeletedAtIsNull(account.getMember().getId()));
        if (linked.isPresent()) {
            return linked.get();
        }

        // 처음 로그인한 소셜 계정. 제공사가 확인하지 않은 이메일은 다른 사람의 것일 수 있어서 연동도 가입도 하지 않는다.
        if (!userInfo.emailVerified() || userInfo.email() == null || userInfo.email().isBlank()) {
            throw new BadRequestException("이메일 제공에 동의하고 이메일 인증을 마친 계정으로만 가입할 수 있습니다.");
        }
        String email = userInfo.email().trim().toLowerCase(Locale.ROOT); // 회원가입과 같은 기준 (MemberService.signup)

        Member member = memberRepository.findByEmailAndDeletedAtIsNull(email)
                .orElseGet(() -> signup(userInfo, email, agreedTerms));
        link(member, userInfo);
        return member;
    }

    private Member signup(OAuthUserInfo userInfo, String email, List<TermsType> agreedTerms) {
        if (agreedTerms == null) {
            // 프론트는 404 를 받으면 약관 동의 화면을 보여 주고, 같은 토큰에 agreedTerms 를 담아 다시 보낸다.
            throw new NotFoundException("가입되지 않은 계정입니다. 약관에 동의하고 가입해 주세요.");
        }
        return memberService.socialSignup(userInfo.provider(), email, agreedTerms);
    }

    private void link(Member member, OAuthUserInfo userInfo) {
        try {
            memberSocialAccountRepository.saveAndFlush(
                    MemberSocialAccount.link(member, userInfo.provider(), userInfo.providerId()));
        } catch (DataIntegrityViolationException e) {
            // 같은 소셜 계정으로 동시에 처음 로그인하면 DB unique 인덱스(uk_member_social_account_provider)에서 걸린다.
            throw new ConflictException("이미 연동된 계정입니다. 다시 로그인해 주세요.");
        }
    }
}
