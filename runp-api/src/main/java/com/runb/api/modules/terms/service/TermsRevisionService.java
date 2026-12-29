package com.runb.api.modules.terms.service;

import com.runb.api.exception.ConflictException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.member.service.AdminValidator;
import com.runb.api.modules.terms.dto.TermsRevisionCreateRequest;
import com.runb.api.modules.terms.dto.TermsRevisionCreateResponse;
import com.runb.api.modules.terms.entity.Terms;
import com.runb.api.modules.terms.entity.TermsRevision;
import com.runb.api.modules.terms.repository.TermsRepository;
import com.runb.api.modules.terms.repository.TermsRevisionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 약관 개정본 추가 (관리자)
 * 동의 기록이 개정본을 가리키므로 기존 개정본 내용은 고치지 않고, 새 개정본을 추가한다.
 * 새 개정본이 최신이 된다 → 이전 개정본에 동의한 회원은 내 약관 동의 내역에서 agreed: false 가 된다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TermsRevisionService {

    private final TermsRepository termsRepository;
    private final TermsRevisionRepository termsRevisionRepository;
    private final AdminValidator adminValidator;

    /**
     * 같은 약관에 같은 version 이 있으면 409. 버전 값의 순서(1.1 다음 1.0 등)는 검사하지 않는다.
     * 관리자가 아니면 403
     */
    @Transactional
    public TermsRevisionCreateResponse addRevision(Long adminId, Long termsId, TermsRevisionCreateRequest request) {
        adminValidator.validateAdmin(adminId);
        Terms terms = termsRepository.findByIdAndDeletedAtIsNull(termsId)
                .orElseThrow(() -> new NotFoundException("존재하지 않는 약관입니다."));

        String version = request.version().strip();
        if (termsRevisionRepository.existsByTermsIdAndVersionAndDeletedAtIsNull(termsId, version)) {
            throw new ConflictException("같은 버전의 개정본이 이미 있습니다: " + version);
        }

        TermsRevision revision = TermsRevision.create(terms, version, request.content(), request.mandatory());
        try {
            termsRevisionRepository.saveAndFlush(revision);
        } catch (DataIntegrityViolationException e) {
            // 동시 요청은 DB unique 인덱스(uk_terms_revision_terms_version)에서 걸린다.
            throw new ConflictException("같은 버전의 개정본이 이미 있습니다: " + version);
        }
        return TermsRevisionCreateResponse.from(revision);
    }
}
