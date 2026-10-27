package com.runb.api.modules.member.service;

import com.runb.api.exception.ConflictException;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.dto.MemberSignupRequest;
import com.runb.api.modules.member.dto.MemberSignupResponse;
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

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private final MemberRepository memberRepository;
    private final MannerscoreRepository mannerscoreRepository;
    private final MemberTermsService memberTermsService;
    private final PasswordEncoder passwordEncoder;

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

    // 중복 확인과 저장 사이에 같은 아이디·이메일로 동시에 가입하면 DB unique 인덱스에서 걸린다.
    private Member saveMember(Member member) {
        try {
            return memberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("이미 사용 중인 아이디 또는 이메일입니다.");
        }
    }
}
