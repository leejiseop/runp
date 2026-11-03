package com.runb.api.modules.terms.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.auth.service.SignupEmailService;
import com.runb.api.modules.member.dto.MemberSignupRequest;
import com.runb.api.modules.member.dto.MemberSignupResponse;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.member.service.AdminValidator;
import com.runb.api.modules.member.service.MemberService;
import com.runb.api.modules.terms.dto.ConsentListResponse;
import com.runb.api.modules.terms.dto.ConsentResponse;
import com.runb.api.modules.terms.dto.TermsConsentStatusResponse;
import com.runb.api.modules.terms.dto.TermsCreateRequest;
import com.runb.api.modules.terms.dto.TermsCreateResponse;
import com.runb.api.modules.terms.dto.TermsDetailResponse;
import com.runb.api.modules.terms.dto.TermsRevisionCreateRequest;
import com.runb.api.modules.terms.entity.TermsType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;

/**
 * 약관 생성 → 개정 → 동의 → 취소 → 동의 내역 흐름을 실제 DB(Flyway 스키마, unique 인덱스 포함)에서 확인
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TermsConsentFlowTest {

    @Autowired
    private TermsService termsService;

    @Autowired
    private TermsRevisionService termsRevisionService;

    @Autowired
    private MemberTermsService memberTermsService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private MemberService memberService;

    // 관리자 id 는 설정(admin.member-ids)에서 읽는데 테스트 회원 id 는 미리 알 수 없어서 mock 으로 바꾼다.
    @MockitoBean
    private AdminValidator adminValidator;

    // 회원가입 이메일 인증은 Redis 를 쓰는데 테스트에는 Redis 가 없어서 mock 으로 바꾼다 (인증을 마친 것으로 본다).
    @MockitoBean
    private SignupEmailService signupEmailService;

    private Member member;
    private Member admin;
    // 필수: 서비스 이용약관 / 선택: 위치정보
    private TermsCreateResponse service;
    private TermsCreateResponse location;

    private static Member member(String loginId) {
        return Member.builder()
                .loginId(loginId)
                .password("encoded")
                .email(loginId + "@test.com")
                .phone("01012345678")
                .build();
    }

    @BeforeEach
    void setUp() {
        member = memberRepository.save(member("terms_runner"));
        admin = memberRepository.save(member("terms_admin"));
        doThrow(new ForbiddenException("관리자 권한이 없습니다.")).when(adminValidator).validateAdmin(member.getId());
        service = termsService.createTerms(admin.getId(), new TermsCreateRequest("SERVICE", "서비스 이용약관", "1.0", "제1조", true));
        location = termsService.createTerms(admin.getId(), new TermsCreateRequest("LOCATION", "위치정보 이용동의", "1.0", "제1조", false));
    }

    private TermsConsentStatusResponse status(TermsType type) {
        return memberTermsService.getMyConsents(member.getId()).consents().stream()
                .filter(consent -> consent.type() == type)
                .findFirst()
                .orElseThrow();
    }

    @Test
    void 약관을_만들면_상세에서_최신_개정본을_돌려준다() {
        TermsDetailResponse detail = termsService.getLatestTerms(TermsType.SERVICE);

        assertThat(detail.termsRevisionId()).isEqualTo(service.termsRevisionId());
        assertThat(detail.title()).isEqualTo("서비스 이용약관");
        assertThat(detail.version()).isEqualTo("1.0");
        assertThat(detail.mandatory()).isTrue();
    }

    @Test
    void 등록되지_않은_약관_종류를_조회하면_404() {
        assertThatThrownBy(() -> termsService.getLatestTerms(TermsType.PRIVACY_COLLECTION))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void 같은_종류의_약관을_또_만들면_409() {
        assertThatThrownBy(() -> termsService.createTerms(admin.getId(),
                new TermsCreateRequest("SERVICE", "다른 제목", "2.0", "본문", true)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void 관리자가_아니면_약관_생성과_개정본_추가는_403() {
        assertThatThrownBy(() -> termsService.createTerms(member.getId(),
                new TermsCreateRequest("PRIVACY_COLLECTION", "개인정보 수집 및 동의", "1.0", "본문", true)))
                .isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> termsRevisionService.addRevision(member.getId(),
                service.termsId(), new TermsRevisionCreateRequest("1.1", "본문", true)))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void 개정본을_추가하면_최신이_된다() {
        Long newRevisionId = termsRevisionService.addRevision(admin.getId(),
                service.termsId(), new TermsRevisionCreateRequest("1.1", "개정 본문", true)).termsRevisionId();

        assertThat(termsService.getLatestTerms(TermsType.SERVICE).termsRevisionId()).isEqualTo(newRevisionId);
    }

    @Test
    void 같은_약관에_같은_버전을_추가하면_409_없는_약관이면_404() {
        assertThatThrownBy(() -> termsRevisionService.addRevision(admin.getId(),
                service.termsId(), new TermsRevisionCreateRequest("1.0", "본문", true)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> termsRevisionService.addRevision(admin.getId(),
                Long.MAX_VALUE, new TermsRevisionCreateRequest("1.0", "본문", true)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void 동의하면_저장된_동의를_돌려주고_동의_내역에서_agreed_가_된다() {
        ConsentListResponse response = memberTermsService.agree(
                member.getId(), List.of(service.termsRevisionId(), location.termsRevisionId()));

        assertThat(response.consents()).extracting(ConsentResponse::type)
                .containsExactly(TermsType.SERVICE, TermsType.LOCATION);
        assertThat(response.consents()).allSatisfy(consent -> assertThat(consent.agreedAt()).isNotNull());

        TermsConsentStatusResponse serviceStatus = status(TermsType.SERVICE);
        assertThat(serviceStatus.agreed()).isTrue();
        assertThat(serviceStatus.agreedVersion()).isEqualTo("1.0");
        assertThat(serviceStatus.revokedAt()).isNull();
    }

    @Test
    void 동의한_적_없으면_agreed_false_이고_동의_정보는_null() {
        TermsConsentStatusResponse locationStatus = status(TermsType.LOCATION);

        assertThat(locationStatus.agreed()).isFalse();
        assertThat(locationStatus.agreedVersion()).isNull();
        assertThat(locationStatus.agreedAt()).isNull();
    }

    @Test
    void 개인정보_처리방침은_동의_내역에서_뺀다() {
        termsService.createTerms(admin.getId(), new TermsCreateRequest("PRIVACY_POLICY", "개인정보 처리방침", "1.0", "본문", false));

        assertThat(memberTermsService.getMyConsents(member.getId()).consents())
                .extracting(TermsConsentStatusResponse::type)
                .containsExactly(TermsType.SERVICE, TermsType.LOCATION);
    }

    @Test
    void 새_개정본이_나오면_이전_개정본_동의는_agreed_false_로_보인다() {
        memberTermsService.agree(member.getId(), List.of(service.termsRevisionId()));
        termsRevisionService.addRevision(admin.getId(), service.termsId(), new TermsRevisionCreateRequest("1.1", "개정 본문", true));

        TermsConsentStatusResponse serviceStatus = status(TermsType.SERVICE);
        assertThat(serviceStatus.agreed()).isFalse();
        assertThat(serviceStatus.version()).isEqualTo("1.1");
        assertThat(serviceStatus.agreedVersion()).isEqualTo("1.0");
    }

    @Test
    void 회원가입_때_동의한_약관이_동의_내역에_동의_중으로_보인다() {
        // 예전 화면처럼 개인정보 처리방침을 함께 보내도 가입된다
        MemberSignupResponse signed = memberService.signup(new MemberSignupRequest(
                "terms_signup", "runP@1234", "terms_signup@test.com", "verified-token", "010-1234-5678",
                List.of(TermsType.SERVICE, TermsType.PRIVACY_POLICY)
        ));

        List<TermsConsentStatusResponse> consents = memberTermsService.getMyConsents(signed.id()).consents();
        assertThat(consents).filteredOn(consent -> consent.type() == TermsType.SERVICE)
                .singleElement()
                .satisfies(consent -> {
                    assertThat(consent.agreed()).isTrue();
                    assertThat(consent.agreedVersion()).isEqualTo("1.0");
                });
        // 동의하지 않은 선택 약관은 행이 없어도 agreed: false 로 보이고, 나중에 동의할 수 있다
        assertThat(consents).filteredOn(consent -> consent.type() == TermsType.LOCATION)
                .singleElement()
                .satisfies(consent -> assertThat(consent.agreed()).isFalse());
    }

    @Test
    void 회원가입_때_필수_약관에_동의하지_않으면_400() {
        assertThatThrownBy(() -> memberService.signup(new MemberSignupRequest(
                "terms_signup", "runP@1234", "terms_signup@test.com", "verified-token", "010-1234-5678",
                List.of(TermsType.LOCATION)
        )))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("SERVICE");
    }

    @Test
    void 중복_ID_나_최신이_아닌_개정본에_동의하면_400() {
        assertThatThrownBy(() -> memberTermsService.agree(
                member.getId(), List.of(service.termsRevisionId(), service.termsRevisionId())))
                .isInstanceOf(BadRequestException.class);

        termsRevisionService.addRevision(admin.getId(), service.termsId(), new TermsRevisionCreateRequest("1.1", "개정 본문", true));
        assertThatThrownBy(() -> memberTermsService.agree(member.getId(), List.of(service.termsRevisionId())))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void 없는_개정본에_동의하면_404() {
        assertThatThrownBy(() -> memberTermsService.agree(member.getId(), List.of(Long.MAX_VALUE)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void 이미_동의_중인_개정본에_또_동의하면_409() {
        memberTermsService.agree(member.getId(), List.of(location.termsRevisionId()));

        assertThatThrownBy(() -> memberTermsService.agree(member.getId(), List.of(location.termsRevisionId())))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void 선택_약관_동의를_취소하면_철회일시가_남고_다시_동의할_수_있다() {
        memberTermsService.agree(member.getId(), List.of(location.termsRevisionId()));

        memberTermsService.revoke(member.getId(), location.termsRevisionId());

        TermsConsentStatusResponse revoked = status(TermsType.LOCATION);
        assertThat(revoked.agreed()).isFalse();
        assertThat(revoked.revokedAt()).isNotNull();

        // 철회한 행은 그대로 두고 새 행을 추가한다 (부분 unique 인덱스는 철회하지 않은 동의만 본다)
        memberTermsService.agree(member.getId(), List.of(location.termsRevisionId()));
        TermsConsentStatusResponse reagreed = status(TermsType.LOCATION);
        assertThat(reagreed.agreed()).isTrue();
        assertThat(reagreed.revokedAt()).isNull();
    }

    @Test
    void 필수_약관_동의는_취소할_수_없다_403() {
        memberTermsService.agree(member.getId(), List.of(service.termsRevisionId()));

        assertThatThrownBy(() -> memberTermsService.revoke(member.getId(), service.termsRevisionId()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void 동의_중이_아니거나_없는_개정본을_취소하면_404() {
        assertThatThrownBy(() -> memberTermsService.revoke(member.getId(), location.termsRevisionId()))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> memberTermsService.revoke(member.getId(), Long.MAX_VALUE))
                .isInstanceOf(NotFoundException.class);
    }
}
