package com.runb.api.modules.notice.repository;

import com.runb.api.modules.notice.entity.Notice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface NoticeRepository extends JpaRepository<Notice, Long> {

    // 공지 목록. 정렬은 Pageable 로 넘긴다 (최신순).
    Page<Notice> findByDeletedAtIsNull(Pageable pageable);

    Optional<Notice> findByIdAndDeletedAtIsNull(Long id);
}
