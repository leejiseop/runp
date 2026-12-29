package com.runb.api.modules.auth.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.auth.oauth.OAuthProvider;
import com.runb.api.modules.auth.oauth.OAuthUserInfo;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.entity.MemberSocialAccount;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.member.repository.MemberSocialAccountRepository;
import com.runb.api.modules.member.service.MemberService;
import com.runb.api.modules.terms.entity.TermsType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OAuthAccountServiceTest {

    @Mock
    private MemberSocialAccountRepository memberSocialAccountRepository;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private MemberService memberService;

    private OAuthAccountService oAuthAccountService;

    @BeforeEach
    void setUp() {
        oAuthAccountService = new OAuthAccountService(memberSocialAccountRepository, memberRepository, memberService);
    }

    private static OAuthUserInfo googleUser(String email, boolean emailVerified) {
        return new OAuthUserInfo(OAuthProvider.GOOGLE, "google-sub-123", email, emailVerified);
    }

    private static Member member(Long id, String email) {
        return Member.builder().id(id).loginId("runner01").password("encoded").email(email).phone("01012345678").build();
    }

    private void notLinkedYet() {
        when(memberSocialAccountRepository.findByProviderAndProviderIdAndDeletedAtIsNull(OAuthProvider.GOOGLE, "google-sub-123"))
                .thenReturn(Optional.empty());
    }

    @Test
    void 이미_연동된_소셜_계정이면_그_회원으로_로그인하고_새로_연동하지_않는다() {
        Member member = member(1L, "runner@runp.kr");
        when(memberSocialAccountRepository.findByProviderAndProviderIdAndDeletedAtIsNull(OAuthProvider.GOOGLE, "google-sub-123"))
                .thenReturn(Optional.of(MemberSocialAccount.link(member, OAuthProvider.GOOGLE, "google-sub-123")));
        when(memberRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(member));

        // 연동된 뒤에는 구글 계정의 이메일이 바뀌었거나 미인증이어도 sub 로 찾는다.
        Member found = oAuthAccountService.findOrSignup(googleUser("changed@gmail.com", false), null);

        assertThat(found).isSameAs(member);
        verify(memberSocialAccountRepository, never()).saveAndFlush(any());
        verify(memberService, never()).socialSignup(any(), any(), any());
    }

    @Test
    void 같은_이메일로_가입한_회원이_있으면_그_회원에_연동한다() {
        notLinkedYet();
        Member member = member(1L, "runner@gmail.com");
        when(memberRepository.findByEmailAndDeletedAtIsNull("runner@gmail.com")).thenReturn(Optional.of(member));

        Member found = oAuthAccountService.findOrSignup(googleUser("Runner@Gmail.com", true), null);

        assertThat(found).isSameAs(member);
        ArgumentCaptor<MemberSocialAccount> linked = ArgumentCaptor.forClass(MemberSocialAccount.class);
        verify(memberSocialAccountRepository).saveAndFlush(linked.capture());
        assertThat(linked.getValue().getMember()).isSameAs(member);
        assertThat(linked.getValue().getProvider()).isEqualTo(OAuthProvider.GOOGLE);
        assertThat(linked.getValue().getProviderId()).isEqualTo("google-sub-123");
        verify(memberService, never()).socialSignup(any(), any(), any());
    }

    @Test
    void 가입되지_않은_계정이고_약관_동의가_없으면_404_이고_가입하지_않는다() {
        notLinkedYet();
        when(memberRepository.findByEmailAndDeletedAtIsNull("runner@gmail.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> oAuthAccountService.findOrSignup(googleUser("runner@gmail.com", true), null))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("가입되지 않은 계정입니다. 약관에 동의하고 가입해 주세요.");
        verify(memberService, never()).socialSignup(any(), any(), any());
        verify(memberSocialAccountRepository, never()).saveAndFlush(any());
    }

    @Test
    void 가입되지_않은_계정이고_약관_동의가_있으면_가입하고_연동한다() {
        notLinkedYet();
        when(memberRepository.findByEmailAndDeletedAtIsNull("runner@gmail.com")).thenReturn(Optional.empty());
        Member created = member(2L, "runner@gmail.com");
        List<TermsType> agreedTerms = List.of(TermsType.SERVICE, TermsType.PRIVACY_COLLECTION);
        when(memberService.socialSignup(OAuthProvider.GOOGLE, "runner@gmail.com", agreedTerms)).thenReturn(created);

        Member found = oAuthAccountService.findOrSignup(googleUser("runner@gmail.com", true), agreedTerms);

        assertThat(found).isSameAs(created);
        ArgumentCaptor<MemberSocialAccount> linked = ArgumentCaptor.forClass(MemberSocialAccount.class);
        verify(memberSocialAccountRepository).saveAndFlush(linked.capture());
        assertThat(linked.getValue().getMember()).isSameAs(created);
    }

    @Test
    void 처음_로그인인데_구글이_이메일을_인증하지_않았으면_400_이고_연동도_가입도_하지_않는다() {
        notLinkedYet();

        assertThatThrownBy(() -> oAuthAccountService.findOrSignup(googleUser("runner@gmail.com", false), List.of()))
                .isInstanceOf(BadRequestException.class);
        verify(memberRepository, never()).findByEmailAndDeletedAtIsNull(any());
        verify(memberSocialAccountRepository, never()).saveAndFlush(any());
        verify(memberService, never()).socialSignup(any(), any(), any());
    }

    @Test
    void 처음_로그인인데_이메일이_없으면_400() {
        notLinkedYet();

        assertThatThrownBy(() -> oAuthAccountService.findOrSignup(googleUser(null, true), List.of()))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void 같은_소셜_계정으로_동시에_처음_로그인해_DB_unique_에_걸리면_409() {
        notLinkedYet();
        when(memberRepository.findByEmailAndDeletedAtIsNull("runner@gmail.com")).thenReturn(Optional.of(member(1L, "runner@gmail.com")));
        when(memberSocialAccountRepository.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("uk_member_social_account_provider"));

        assertThatThrownBy(() -> oAuthAccountService.findOrSignup(googleUser("runner@gmail.com", true), null))
                .isInstanceOf(ConflictException.class);
    }
}
