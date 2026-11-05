package com.runb.api.modules.terms.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.terms.dto.ConsentListResponse;
import com.runb.api.modules.terms.dto.ConsentResponse;
import com.runb.api.modules.terms.dto.TermsConsentStatusListResponse;
import com.runb.api.modules.terms.dto.TermsConsentStatusResponse;
import com.runb.api.modules.terms.entity.MemberTerms;
import com.runb.api.modules.terms.entity.TermsRevision;
import com.runb.api.modules.terms.entity.TermsType;
import com.runb.api.modules.terms.repository.MemberTermsRepository;
import com.runb.api.modules.terms.repository.TermsRevisionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberTermsService {

    // 마지막 동의: 동의일시가 가장 늦은 것. 같으면 나중에 저장한(id 가 큰) 것
    private static final Comparator<MemberTerms> BY_AGREED_AT = Comparator
            .comparing(MemberTerms::getAgreedAt, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(MemberTerms::getId);

    private final TermsRevisionRepository termsRevisionRepository;
    private final MemberTermsRepository memberTermsRepository;
    private final MemberRepository memberRepository;

    /**
     * 회원가입 때 약관 동의를 저장한다.
     * 약관마다 가장 최근 개정본에 동의한 것으로 기록하고, 필수 약관에 동의하지 않았으면 가입을 막는다.
     * 개인정보 처리방침(PRIVACY_POLICY)은 동의 항목이 아니라 안내 문서라 필수로 보지도, 저장하지도 않는다.
     * 예전 화면은 개인정보 처리방침도 동의 목록에 넣어 보내므로, 보내도 오류 없이 무시한다.
     */
    @Transactional
    public void agreeOnSignup(Member member, Set<TermsType> agreedTypes) {
        List<TermsRevision> latestRevisions = findLatestConsentRevisions();

        Set<TermsType> registeredTypes = latestRevisions.stream()
                .map(revision -> revision.getTerms().getType())
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(TermsType.class)));
        Set<TermsType> unknownTypes = agreedTypes.stream()
                .filter(type -> type != TermsType.PRIVACY_POLICY && !registeredTypes.contains(type))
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

        saveSignupAgreements(member, latestRevisions.stream()
                .filter(revision -> agreedTypes.contains(revision.getTerms().getType()))
                .toList());
    }

    /**
     * 게스트로 가입할 때: 등록된 동의 항목 약관을 선택 약관까지 모두 동의한 것으로 기록한다.
     * 개인정보 처리방침(PRIVACY_POLICY)은 안내 문서라 agreeOnSignup 과 같이 저장하지 않는다.
     */
    @Transactional
    public void agreeAllOnSignup(Member member) {
        saveSignupAgreements(member, findLatestConsentRevisions());
    }

    private List<TermsRevision> findLatestConsentRevisions() {
        return termsRevisionRepository.findLatestRevisions().stream()
                .filter(revision -> revision.getTerms().getType() != TermsType.PRIVACY_POLICY)
                .toList();
    }

    private void saveSignupAgreements(Member member, List<TermsRevision> revisions) {
        OffsetDateTime agreedAt = OffsetDateTime.now();
        List<MemberTerms> agreements = revisions.stream()
                .map(revision -> MemberTerms.builder()
                        .member(member)
                        .termsRevision(revision)
                        .agreedAt(agreedAt)
                        .build())
                .toList();
        memberTermsRepository.saveAll(agreements);
    }

    /**
     * 내 약관 동의 내역: 약관마다 최신 개정본 기준으로 현재 동의 중인지 계산한다.
     * 개인정보 처리방침(PRIVACY_POLICY)은 동의 항목이 아니라 안내 문서라 뺀다.
     */
    public TermsConsentStatusListResponse getMyConsents(Long memberId) {
        List<TermsRevision> latestRevisions = termsRevisionRepository.findLatestRevisions().stream()
                .filter(revision -> revision.getTerms().getType() != TermsType.PRIVACY_POLICY)
                .sorted(Comparator.comparing(revision -> revision.getTerms().getId()))
                .toList();

        // 약관 id → 그 약관(모든 개정본)에 대한 내 동의·철회 이력
        Map<Long, List<MemberTerms>> historyByTerms = memberTermsRepository.findAllWithRevisionByMemberId(memberId)
                .stream()
                .collect(Collectors.groupingBy(agreement -> agreement.getTermsRevision().getTerms().getId()));

        List<TermsConsentStatusResponse> consents = latestRevisions.stream()
                .map(latest -> {
                    List<MemberTerms> history = historyByTerms.getOrDefault(latest.getTerms().getId(), List.of());
                    boolean agreed = history.stream()
                            .anyMatch(agreement -> agreement.isActive()
                                    && agreement.getTermsRevision().getId().equals(latest.getId()));
                    MemberTerms lastAgreement = history.stream().max(BY_AGREED_AT).orElse(null);
                    return TermsConsentStatusResponse.of(latest, agreed, lastAgreement);
                })
                .toList();
        return new TermsConsentStatusListResponse(consents);
    }

    /**
     * 약관 동의: 한 요청의 동의는 모두 한 트랜잭션 (하나라도 실패하면 전부 저장하지 않는다)
     * - 400: 중복 ID, 최신 개정본이 아님
     * - 404: 존재하지 않는 개정본 ID
     * - 409: 이미 동의 중인 개정본
     * 철회한 뒤 다시 동의하면 새 행을 추가한다. 이전 개정본의 동의는 자동으로 철회하지 않는다 (이력으로 남김).
     */
    @Transactional
    public ConsentListResponse agree(Long memberId, List<Long> termsRevisionIds) {
        Set<Long> uniqueIds = new HashSet<>(termsRevisionIds);
        if (uniqueIds.size() != termsRevisionIds.size()) {
            throw new BadRequestException("중복된 개정본 ID 가 있습니다.");
        }

        Map<Long, TermsRevision> revisions = termsRevisionRepository.findAllWithTermsByIdIn(uniqueIds).stream()
                .collect(Collectors.toMap(TermsRevision::getId, Function.identity()));
        List<Long> missingIds = termsRevisionIds.stream().filter(id -> !revisions.containsKey(id)).toList();
        if (!missingIds.isEmpty()) {
            throw new NotFoundException("존재하지 않는 개정본입니다: " + missingIds);
        }

        Set<Long> latestIds = termsRevisionRepository.findLatestRevisions().stream()
                .map(TermsRevision::getId)
                .collect(Collectors.toSet());
        List<Long> outdatedIds = termsRevisionIds.stream().filter(id -> !latestIds.contains(id)).toList();
        if (!outdatedIds.isEmpty()) {
            throw new BadRequestException("최신 개정본이 아닙니다: " + outdatedIds);
        }

        List<Long> alreadyAgreedIds = memberTermsRepository.findActiveByMemberIdAndTermsRevisionIds(memberId, uniqueIds)
                .stream()
                .map(agreement -> agreement.getTermsRevision().getId())
                .toList();
        if (!alreadyAgreedIds.isEmpty()) {
            throw new ConflictException("이미 동의 중인 개정본입니다: " + alreadyAgreedIds);
        }

        Member member = memberRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));
        OffsetDateTime agreedAt = OffsetDateTime.now();
        List<MemberTerms> agreements = termsRevisionIds.stream()
                .map(id -> MemberTerms.agree(member, revisions.get(id), agreedAt))
                .toList();
        try {
            memberTermsRepository.saveAllAndFlush(agreements);
        } catch (DataIntegrityViolationException e) {
            // 확인과 저장 사이에 같은 개정본에 동시에 동의하면 DB 부분 unique 인덱스(uk_member_terms_active)에서 걸린다.
            throw new ConflictException("이미 동의 중인 개정본이 있습니다.");
        }

        return new ConsentListResponse(agreements.stream().map(ConsentResponse::from).toList());
    }

    /**
     * 약관 동의 취소: 행을 지우지 않고 revoked_at 에 현재 시각을 기록한다 (동의·철회 이력은 증빙으로 남긴다).
     * - 403: 필수 약관은 취소할 수 없다 (필수 약관 동의를 거두려면 회원 탈퇴)
     * - 404: 존재하지 않는 개정본이거나, 현재 동의 중이 아님 (이미 철회했거나 동의한 적 없음)
     */
    @Transactional
    public void revoke(Long memberId, Long termsRevisionId) {
        TermsRevision revision = termsRevisionRepository.findByIdAndDeletedAtIsNull(termsRevisionId)
                .orElseThrow(() -> new NotFoundException("존재하지 않는 개정본입니다."));
        if (revision.isMandatory()) {
            throw new ForbiddenException("필수 약관은 동의를 취소할 수 없습니다.");
        }

        MemberTerms agreement = memberTermsRepository.findActive(memberId, termsRevisionId)
                .orElseThrow(() -> new NotFoundException("현재 동의 중인 약관이 아닙니다."));
        agreement.revoke(OffsetDateTime.now());
    }
}
