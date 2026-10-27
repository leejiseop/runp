package com.runb.api.modules.terms.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.terms.entity.MemberTerms;
import com.runb.api.modules.terms.entity.TermsRevision;
import com.runb.api.modules.terms.entity.TermsType;
import com.runb.api.modules.terms.repository.MemberTermsRepository;
import com.runb.api.modules.terms.repository.TermsRevisionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberTermsService {

    private final TermsRevisionRepository termsRevisionRepository;
    private final MemberTermsRepository memberTermsRepository;

    /**
     * 회원가입 때 약관 동의를 저장한다.
     * 약관마다 가장 최근 개정본에 동의한 것으로 기록하고, 필수 약관에 동의하지 않았으면 가입을 막는다.
     */
    @Transactional
    public void agreeOnSignup(Member member, Set<TermsType> agreedTypes) {
        List<TermsRevision> latestRevisions = termsRevisionRepository.findLatestRevisions();

        Set<TermsType> registeredTypes = latestRevisions.stream()
                .map(revision -> revision.getTerms().getType())
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(TermsType.class)));
        Set<TermsType> unknownTypes = agreedTypes.stream()
                .filter(type -> !registeredTypes.contains(type))
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(TermsType.class)));
        if (!unknownTypes.isEmpty()) {
            throw new BadRequestException("등록되지 않은 약관입니다: " + unknownTypes);
        }

        List<TermsType> missingMandatory = latestRevisions.stream()
                .filter(revision -> Boolean.TRUE.equals(revision.getIsMandatory()))
                .map(revision -> revision.getTerms().getType())
                .filter(type -> !agreedTypes.contains(type))
                .toList();
        if (!missingMandatory.isEmpty()) {
            throw new BadRequestException("필수 약관에 동의해야 합니다: " + missingMandatory);
        }

        OffsetDateTime agreedAt = OffsetDateTime.now();
        List<MemberTerms> agreements = latestRevisions.stream()
                .filter(revision -> agreedTypes.contains(revision.getTerms().getType()))
                .map(revision -> MemberTerms.builder()
                        .member(member)
                        .termsRevision(revision)
                        .agreedAt(agreedAt)
                        .build())
                .toList();
        memberTermsRepository.saveAll(agreements);
    }
}
