package com.runb.api.modules.auth.service;

import com.runb.api.modules.auth.dto.AuthResult;
import com.runb.api.modules.auth.dto.LoginRequest;
import com.runb.api.modules.auth.dto.LoginResponse;
import com.runb.api.modules.auth.repository.RefreshTokenRepository;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.terms.dto.TermsConsentStatusResponse;
import com.runb.api.modules.terms.entity.Terms;
import com.runb.api.modules.terms.entity.TermsRevision;
import com.runb.api.modules.terms.entity.TermsType;
import com.runb.api.modules.terms.repository.TermsRepository;
import com.runb.api.modules.terms.repository.TermsRevisionRepository;
import com.runb.api.modules.terms.service.MemberTermsService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 게스트 가입 → 로그인 → 같은 아이디·비밀번호로 다시 로그인하는 흐름을 실제 DB 스키마(unique 인덱스 포함)에서 확인
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class GuestLoginFlowTest {

    @Autowired
    private GuestLoginService guestLoginService;

    @Autowired
    private AuthService authService;

    @Autowired
    private MemberTermsService memberTermsService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private MannerscoreRepository mannerscoreRepository;

    @Autowired
    private TermsRepository termsRepository;

    @Autowired
    private TermsRevisionRepository termsRevisionRepository;

    @Autowired
    private EntityManager entityManager;

    // 토큰을 발급할 때 refresh token 을 Redis 에 저장하는데, 테스트에는 Redis 가 없어서 mock 으로 바꾼다.
    @MockitoBean
    private RefreshTokenRepository refreshTokenRepository;

    private void registerTerms(TermsType type, boolean mandatory) {
        Terms terms = termsRepository.save(Terms.create(type, type.name()));
        termsRevisionRepository.save(TermsRevision.create(terms, "1.0", "내용", mandatory));
    }

    @Test
    void 게스트로_로그인하면_계정이_새로_만들어지고_선택_약관까지_동의되며_같은_비밀번호로_다시_로그인할_수_있다() {
        registerTerms(TermsType.SERVICE, true);
        registerTerms(TermsType.PRIVACY_COLLECTION, true);
        registerTerms(TermsType.LOCATION, false);

        AuthResult<LoginResponse> result = guestLoginService.login();
        entityManager.flush();
        entityManager.clear();

        LoginResponse.MemberInfo info = result.body().member();
        assertThat(result.refreshToken()).isNotBlank();
        assertThat(result.body().token().accessToken()).isNotBlank();
        assertThat(info.loginId()).matches("guest_[0-9a-f]{12}");
        assertThat(info.email()).isEqualTo(info.loginId() + "@runp.com");
        assertThat(info.hasPassword()).isTrue();

        Member saved = memberRepository.findByIdAndDeletedAtIsNull(info.id()).orElseThrow();
        assertThat(saved.getPhone()).isEqualTo("01012341234");
        assertThat(mannerscoreRepository.findAll())
                .anyMatch(score -> score.getMember().getId().equals(info.id()));

        assertThat(memberTermsService.getMyConsents(info.id()).consents())
                .hasSize(3)
                .allMatch(TermsConsentStatusResponse::agreed);

        // "원래 기능대로" 아이디·비밀번호 로그인도 된다
        AuthResult<LoginResponse> again = authService.login(new LoginRequest(info.loginId(), "pass1234!"));
        assertThat(again.body().member().id()).isEqualTo(info.id());
    }

    @Test
    void 게스트를_여러_명_만들어도_아이디와_이메일이_겹치지_않고_같은_휴대폰_번호로_가입된다() {
        LoginResponse.MemberInfo first = guestLoginService.login().body().member();
        LoginResponse.MemberInfo second = guestLoginService.login().body().member();
        entityManager.flush();

        assertThat(first.id()).isNotEqualTo(second.id());
        assertThat(first.loginId()).isNotEqualTo(second.loginId());
        assertThat(first.email()).isNotEqualTo(second.email());
    }
}
