package com.runb.api.modules.member.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.auth.service.AuthService;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.dto.MemberSignupRequest;
import com.runb.api.modules.member.dto.MemberSignupResponse;
import com.runb.api.modules.member.dto.MemberWithdrawRequest;
import com.runb.api.modules.member.dto.PasswordChangeRequest;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.terms.entity.TermsType;
import com.runb.api.modules.terms.service.MemberTermsService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private final MemberRepository memberRepository;
    private final MannerscoreRepository mannerscoreRepository;
    private final MemberTermsService memberTermsService;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;

    /**
     * 회원가입: 아이디·이메일 중복 확인 → 회원 저장(비밀번호는 해시) → 매너 점수 초기값 저장 → 약관 동의 저장
     * 약관 동의 저장이 실패하면 회원 저장도 함께 취소된다.
     */
    @Transactional
    public MemberSignupResponse signup(MemberSignupRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);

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

        //삼항 연산자 동작:
        Set<TermsType> agreedTypes = request.agreedTerms().isEmpty()// 약관을 하나도 동의하지 않은 경우 (isEmpty()가 true):
                ? EnumSet.noneOf(TermsType.class)
                : EnumSet.copyOf(request.agreedTerms()); //동의한 약관이 있는 경우 (isEmpty()가 false). EnumSet.copyOf(...) : 사용자가 동의한 약관들을 복사해서 EnumSet으로 만듭니다.
        // TODO: 약관 데이터 준비되면 주석 해제
//        memberTermsService.agreeOnSignup(savedMember, agreedTypes);// 약관 동의

        return MemberSignupResponse.from(savedMember);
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

        if (!passwordEncoder.matches(request.currentPassword(), member.getPassword())) {
            throw new BadRequestException("현재 비밀번호가 올바르지 않습니다.");
        }
        if (passwordEncoder.matches(request.newPassword(), member.getPassword())) {
            throw new BadRequestException("현재 비밀번호와 다른 비밀번호를 입력해 주세요.");
        }

        member.changePassword(passwordEncoder.encode(request.newPassword()));
    }

    /**
     * 회원 탈퇴: 비밀번호 확인 → 개인정보 마스킹 + soft delete → 로그인 토큰(refresh token) 삭제
     * 기획서 9장 "민감정보는 마스킹 처리하고, 데이터는 삭제하지 않는다" — 작성한 코스·후기·매너점수 등은 그대로 둔다.
     * 비밀번호가 틀리면 401 이 아니라 400 (401 은 프론트가 access token 만료로 보고 재발급을 시도한다)
     * 이미 발급된 access token 은 남은 수명(최대 30분) 동안 살아 있지만, 탈퇴한 회원은 재발급·로그인이 되지 않는다.
     */
    @Transactional
    public void withdraw(Long memberId, MemberWithdrawRequest request) {
        Member member = memberRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));

        if (!passwordEncoder.matches(request.password(), member.getPassword())) {
            throw new BadRequestException("비밀번호가 올바르지 않습니다.");
        }

        member.withdraw(passwordEncoder.encode(UUID.randomUUID().toString()));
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
}
