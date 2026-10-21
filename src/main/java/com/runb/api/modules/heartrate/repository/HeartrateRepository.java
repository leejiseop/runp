package com.runb.api.modules.heartrate.repository;

import com.runb.api.modules.heartrate.entity.Heartrate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface HeartrateRepository extends JpaRepository<Heartrate, Long> {
}
