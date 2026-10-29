package com.runb.api.modules.inquiry.repository;

import com.runb.api.modules.inquiry.entity.Inquiry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface InquiryRepository extends JpaRepository<Inquiry, Long> {

    // 나의 민원 목록. 정렬은 Pageable 로 넘긴다 (최신순).
    Page<Inquiry> findByMemberIdAndDeletedAtIsNull(Long memberId, Pageable pageable);

    Optional<Inquiry> findByIdAndDeletedAtIsNull(Long id);
}
