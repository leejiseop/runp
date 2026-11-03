package com.runb.api.modules.auth.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.auth.oauth.OAuthProvider;
import com.runb.api.modules.auth.oauth.OAuthUserInfo;
import com.runb.api.modules.auth.repository.RefreshTokenRepository;
import com.runb.api.modules.member.dto.MemberWithdrawRequest;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.entity.MemberSocialAccount;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.member.repository.MemberSocialAccountRepository;
import com.runb.api.modules.member.service.MemberService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 소셜 로그인 가입 → 다시 로그인 → 탈퇴 → 같은 계정으로 재가입 흐름을 실제 DB(Flyway V9 스키마, 부분 unique 인덱스 포함)에서 확인
 * 토큰 검증(OAuthVerifier)은 GoogleOAuthVerifierTest 에서 따로 확인하고, 여기서는 검증을 마친 사용자 정보로 시작한다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OAuthLoginFlowTest {

    @Autowired
    private OAuthAccountService oAuthAccountService;

    @Autowired
    private MemberService memberService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private MemberSocialAccountRepository memberSocialAccountRepository;

    @Autowired
    private EntityManager entityManager;

    // 탈퇴할 때 refresh token(Redis)을 지우는데, 테스트에는 Redis 가 없어서 mock 으로 바꾼다.
    @MockitoBean
    private RefreshTokenRepository refreshTokenRepository;

    private static OAuthUserInfo googleUser(String sub, String email) {
        return new OAuthUserInfo(OAuthProvider.GOOGLE, sub, email, true);
    }

    @Test
    void 처음_로그인하면_비밀번호_없이_가입하고_다음부터는_같은_회원으로_로그인한다() {
        Member signedUp = oAuthAccountService.findOrSignup(googleUser("sub-new", "New.Runner@gmail.com"), List.of());
        entityManager.flush();
        entityManager.clear();

        Member saved = memberRepository.findByIdAndDeletedAtIsNull(signedUp.getId()).orElseThrow();
        assertThat(saved.getLoginId()).matches("google_[0-9a-f]{12}");
        assertThat(saved.getEmail()).isEqualTo("new.runner@gmail.com");
        assertThat(saved.getPassword()).isNull();
        assertThat(saved.getPhone()).isNull();

        // 두 번째 로그인은 약관 동의 없이 sub 로 찾는다.
        Member again = oAuthAccountService.findOrSignup(googleUser("sub-new", "new.runner@gmail.com"), null);
        assertThat(again.getId()).isEqualTo(signedUp.getId());
        assertThat(again.getLoginId()).isEqualTo(saved.getLoginId());
    }

    @Test
    void 같은_이메일로_아이디_가입한_회원은_구글_계정이_연동된다() {
        Member existing = memberRepository.save(Member.builder()
                .loginId("oauthrunner")
                .password("encoded")
                .email("oauth.runner@gmail.com")
                .phone("01012345678")
                .build());

        Member found = oAuthAccountService.findOrSignup(googleUser("sub-existing", "oauth.runner@gmail.com"), null);
        entityManager.flush();

        assertThat(found.getId()).isEqualTo(existing.getId());
        MemberSocialAccount linked = memberSocialAccountRepository
                .findByProviderAndProviderIdAndDeletedAtIsNull(OAuthProvider.GOOGLE, "sub-existing")
                .orElseThrow();
        assertThat(linked.getMember().getId()).isEqualTo(existing.getId());
    }

    @Test
    void 카카오로_처음_로그인해도_같은_흐름으로_가입하고_아이디는_kakao_로_시작한다() {
        OAuthUserInfo kakaoUser = new OAuthUserInfo(OAuthProvider.KAKAO, "123456789", "kakao.runner@kakao.com", true);

        Member signedUp = oAuthAccountService.findOrSignup(kakaoUser, List.of());
        entityManager.flush();
        entityManager.clear();

        Member saved = memberRepository.findByIdAndDeletedAtIsNull(signedUp.getId()).orElseThrow();
        assertThat(saved.getLoginId()).matches("kakao_[0-9a-f]{12}");
        assertThat(saved.getPassword()).isNull();
        assertThat(oAuthAccountService.findOrSignup(kakaoUser, null).getId()).isEqualTo(signedUp.getId());
    }

    @Test
    void 구글로_가입한_회원이_같은_이메일의_카카오로_로그인하면_같은_회원에_함께_연동된다() {
        Member signedUp = oAuthAccountService.findOrSignup(googleUser("sub-both", "both@runp.kr"), List.of());
        entityManager.flush();

        Member found = oAuthAccountService.findOrSignup(
                new OAuthUserInfo(OAuthProvider.KAKAO, "987", "both@runp.kr", true), null);
        entityManager.flush();

        assertThat(found.getId()).isEqualTo(signedUp.getId());
        assertThat(memberSocialAccountRepository.findAllByMemberIdAndDeletedAtIsNull(signedUp.getId())).hasSize(2);
    }

    @Test
    void 이메일_제공에_동의하지_않은_카카오_계정은_가입할_수_없다() {
        OAuthUserInfo noEmail = new OAuthUserInfo(OAuthProvider.KAKAO, "555", null, false);

        assertThatThrownBy(() -> oAuthAccountService.findOrSignup(noEmail, List.of()))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("이메일 제공에 동의하고 이메일 인증을 마친 계정으로만 가입할 수 있습니다.");
    }

    @Test
    void 소셜_가입_회원은_비밀번호_없이_탈퇴하고_같은_구글_계정으로_다시_가입할_수_있다() {
        Member signedUp = oAuthAccountService.findOrSignup(googleUser("sub-rejoin", "rejoin@gmail.com"), List.of());
        entityManager.flush();

        memberService.withdraw(signedUp.getId(), new MemberWithdrawRequest(null));
        entityManager.flush();
        entityManager.clear();

        assertThat(memberRepository.findByIdAndDeletedAtIsNull(signedUp.getId())).isEmpty();
        assertThat(memberSocialAccountRepository.findAllByMemberIdAndDeletedAtIsNull(signedUp.getId())).isEmpty();

        // 탈퇴하면 연동이 지워져서 같은 구글 계정은 다시 "가입되지 않은 계정"이 된다.
        assertThatThrownBy(() -> oAuthAccountService.findOrSignup(googleUser("sub-rejoin", "rejoin@gmail.com"), null))
                .isInstanceOf(NotFoundException.class);
        Member rejoined = oAuthAccountService.findOrSignup(googleUser("sub-rejoin", "rejoin@gmail.com"), List.of());
        entityManager.flush();
        assertThat(rejoined.getId()).isNotEqualTo(signedUp.getId());
    }
}
