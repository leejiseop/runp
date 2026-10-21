package com.runb.api.modules.group.repository;

import com.runb.api.modules.group.entity.RunGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RunGroupRepository extends JpaRepository<RunGroup, Long> {
}
