package com.runb.api.modules.member.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.auth.oauth.OAuthProvider;
import com.runb.api.modules.auth.service.AuthService;
import com.runb.api.modules.auth.service.SignupEmailService;
import com.runb.api.modules.crew.service.CrewParticipantService;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.dto.MemberSignupRequest;
import com.runb.api.modules.member.dto.MemberSignupResponse;
import com.runb.api.modules.member.dto.MemberWithdrawRequest;
import com.runb.api.modules.member.dto.PasswordChangeRequest;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.entity.MemberSocialAccount;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.member.repository.MemberSocialAccountRepository;
import com.runb.api.modules.terms.entity.TermsType;
import com.runb.api.modules.terms.service.MemberTermsService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    // 게스트 계정은 모두 같은 비밀번호·휴대폰 번호로 만든다 (휴대폰 번호는 일반 가입처럼 숫자만 저장한다)
    private static final String GUEST_PASSWORD = "pass1234!";
    private static final String GUEST_PHONE = "01012341234";

    private final MemberRepository memberRepository;
    private final MemberSocialAccountRepository memberSocialAccountRepository;
    private final MannerscoreRepository mannerscoreRepository;
    private final MemberTermsService memberTermsService;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;
    private final SignupEmailService signupEmailService;
    private final CrewParticipantService crewParticipantService;

    /**
     * 회원가입: 이메일 인증 확인 → 아이디·이메일 중복 확인 → 회원 저장(비밀번호는 해시) → 매너 점수 초기값 저장 → 약관 동의 저장
     * 약관 동의 저장이 실패하면 회원 저장도 함께 취소된다.
     * 이메일 인증을 받는 이유는 SignupEmailService 참고 (소셜 로그인 자동 연동).
     */
    @Transactional
    public MemberSignupResponse signup(MemberSignupRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        signupEmailService.checkVerified(email, request.emailVerificationToken());

        if (memberRepository.existsByLoginIdAndDeletedAtIsNull(request.loginId())) {
            throw new ConflictException("이미 사용 중인 아이디입니다.");
        }
        if (memberRepository.existsByEmailAndDeletedAtIsNull(email)) {
            throw new ConflictException("이미 가입된 이메일입니다.");
        }

        Member member = Member.builder()
                .loginId(request.loginId())
                .password(passwordEncoder.encode(request.password()))
                .email(email)
                .phone(request.phone().replace("-", ""))
                .build();
        Member savedMember = saveMember(member);

        // 매너 점수 초기값 (좋아요 20, 싫어요 20, 점수 100)
        mannerscoreRepository.save(Mannerscore.createDefault(savedMember));
        memberTermsService.agreeOnSignup(savedMember, toTermsTypes(request.agreedTerms()));// 약관 동의
        signupEmailService.markUsed(request.emailVerificationToken());

        return MemberSignupResponse.from(savedMember);
    }

    /**
     * 소셜 로그인으로 가입 (OAuthAccountService 가 부른다): 비밀번호·휴대폰 없이 회원 저장 → 매너 점수 초기값 → 약관 동의
     * 같은 이메일 회원이 있으면 부르는 쪽에서 가입 대신 연동하므로, 여기서는 동시 가입만 DB unique 인덱스로 막는다.
     * @param email 소문자로 바꾼 이메일
     */
    @Transactional
    public Member socialSignup(OAuthProvider provider, String email, List<TermsType> agreedTerms) {
        Member savedMember = saveMember(Member.socialSignup(provider.loginIdPrefix(), email));
        mannerscoreRepository.save(Mannerscore.createDefault(savedMember));
        memberTermsService.agreeOnSignup(savedMember, toTermsTypes(agreedTerms));
        return savedMember;
    }

    /**
     * 게스트로 가입 (시연용, GuestLoginService 가 부른다): 임의의 아이디로 회원 저장 → 매너 점수 초기값 → 선택 약관까지 모두 동의
     * 서버가 만든 이메일이라 이메일 인증은 받지 않는다.
     */
    @Transactional
    public Member guestSignup() {
        Member savedMember = saveMember(Member.guestSignup(passwordEncoder.encode(GUEST_PASSWORD), GUEST_PHONE));
        mannerscoreRepository.save(Mannerscore.createDefault(savedMember));
        memberTermsService.agreeAllOnSignup(savedMember);
        return savedMember;
    }

    /**
     * 비밀번호 변경: 현재 비밀번호 확인 → 새 비밀번호 해시로 교체 (트랜잭션이 끝날 때 UPDATE 된다)
     * 현재 비밀번호가 틀리면 401 이 아니라 400 으로 응답한다.
     * 401 은 프론트(authInterceptor)가 access token 만료로 보고 재발급·재시도를 하기 때문이다.
     * 로그인 상태(refresh token)는 그대로 둔다 → 변경한 기기에서는 다시 로그인하지 않아도 된다.
     */
    @Transactional
    public void changePassword(Long memberId, PasswordChangeRequest request) {
        Member member = memberRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));

        if (!member.hasPassword()) {
            throw new BadRequestException("소셜 로그인으로 가입한 회원은 현재 비밀번호가 없습니다. 비밀번호 찾기로 비밀번호를 정해 주세요.");
        }
        if (!passwordEncoder.matches(request.currentPassword(), member.getPassword())) {
            throw new BadRequestException("현재 비밀번호가 올바르지 않습니다.");
        }
        if (passwordEncoder.matches(request.newPassword(), member.getPassword())) {
            throw new BadRequestException("현재 비밀번호와 다른 비밀번호를 입력해 주세요.");
        }

        member.changePassword(passwordEncoder.encode(request.newPassword()));
    }

    /**
     * 회원 탈퇴: 비밀번호 확인 → 참가 중인 모든 모임에서 나가기 → 개인정보 마스킹 + soft delete → 소셜 계정 연동 해제 → 로그인 토큰(refresh token) 삭제
     * 기획서 9장 "민감정보는 마스킹 처리하고, 데이터는 삭제하지 않는다" — 작성한 코스·후기·매너점수 등은 그대로 둔다.
     * 비밀번호가 틀리면 401 이 아니라 400 (401 은 프론트가 access token 만료로 보고 재발급을 시도한다)
     * 소셜 로그인으로 가입해 비밀번호가 없는 회원은 확인할 비밀번호가 없어서 로그인 상태만으로 탈퇴한다.
     * 이미 발급된 access token 은 남은 수명(최대 30분) 동안 살아 있지만, 탈퇴한 회원은 재발급·로그인이 되지 않는다.
     */
    @Transactional
    public void withdraw(Long memberId, MemberWithdrawRequest request) {
        Member member = memberRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));

        if (member.hasPassword()) {
            if (request.password() == null || request.password().isBlank()) {
                throw new BadRequestException("비밀번호를 입력해 주세요.");
            }
            if (!passwordEncoder.matches(request.password(), member.getPassword())) {
                throw new BadRequestException("비밀번호가 올바르지 않습니다.");
            }
        }

        // 회원을 바꾸기 전에 나간다: 모임 참가와 같이 모임 -> 회원 순서로 잠가야 교착이 생기지 않는다
        crewParticipantService.leaveAllOnWithdraw(memberId);
        member.withdraw(passwordEncoder.encode(UUID.randomUUID().toString()));
        // 같은 소셜 계정으로 다시 가입할 수 있게 연동도 지운다.
        memberSocialAccountRepository.findAllByMemberIdAndDeletedAtIsNull(memberId)
                .forEach(MemberSocialAccount::withdraw);
        authService.logout(memberId);
    }

    // 중복 확인과 저장 사이에 같은 아이디·이메일로 동시에 가입하면 DB unique 인덱스에서 걸린다.
    private Member saveMember(Member member) {
        try {
            return memberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("이미 사용 중인 아이디 또는 이메일입니다.");
        }
    }

    // 중복으로 보낸 약관은 한 번만 넘긴다. EnumSet.copyOf 는 빈 목록을 받지 못해서 따로 처리한다.
    private static Set<TermsType> toTermsTypes(List<TermsType> agreedTerms) {
        return agreedTerms.isEmpty() ? EnumSet.noneOf(TermsType.class) : EnumSet.copyOf(agreedTerms);
    }
}
