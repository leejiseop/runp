package com.runb.api.modules.terms.service;

import com.runb.api.exception.ConflictException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.member.service.AdminValidator;
import com.runb.api.modules.terms.dto.TermsCreateRequest;
import com.runb.api.modules.terms.dto.TermsCreateResponse;
import com.runb.api.modules.terms.dto.TermsDetailResponse;
import com.runb.api.modules.terms.entity.Terms;
import com.runb.api.modules.terms.entity.TermsRevision;
import com.runb.api.modules.terms.entity.TermsType;
import com.runb.api.modules.terms.repository.TermsRepository;
import com.runb.api.modules.terms.repository.TermsRevisionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 약관: 상세 조회(최신 개정본), 관리자 약관 생성
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TermsService {

    private final TermsRepository termsRepository;
    private final TermsRevisionRepository termsRevisionRepository;
    private final AdminValidator adminValidator;

    /**
     * 약관 상세: 항상 최신 개정본을 돌려준다. 이전 버전 조회는 지원하지 않는다.
     */
    public TermsDetailResponse getLatestTerms(TermsType type) {
        return termsRevisionRepository.findLatestRevisionByType(type)
                .map(TermsDetailResponse::from)
                .orElseThrow(() -> new NotFoundException("등록된 약관이 없습니다: " + type));
    }

    /**
     * 약관 생성: terms 와 최초 개정본(terms_revision)을 한 트랜잭션에서 저장한다.
     * 저장 즉시 사용자에게 노출된다 (임시 저장 없음).
     * 같은 type 이 이미 있으면 409 (새 개정본은 개정본 추가 API 로), 관리자가 아니면 403
     */
    @Transactional
    public TermsCreateResponse createTerms(Long adminId, TermsCreateRequest request) {
        adminValidator.validateAdmin(adminId);
        TermsType type = TermsType.valueOf(request.type());
        if (termsRepository.existsByTypeAndDeletedAtIsNull(type)) {
            throw new ConflictException("같은 종류의 약관이 이미 있습니다: " + type);
        }

        Terms terms = Terms.create(type, request.title().strip());
        TermsRevision revision = TermsRevision.create(
                terms,
                request.version().strip(),
                request.content(),
                request.mandatory()
        );
        try {
            termsRepository.saveAndFlush(terms);
            termsRevisionRepository.saveAndFlush(revision);
        } catch (DataIntegrityViolationException e) {
            // 존재 확인과 저장 사이에 같은 type 으로 동시에 생성하면 DB unique 인덱스(uk_terms_type)에서 걸린다.
            throw new ConflictException("같은 종류의 약관이 이미 있습니다: " + type);
        }
        return TermsCreateResponse.from(revision);
    }
}
