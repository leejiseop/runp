package com.runb.api.modules.group.repository;

import com.runb.api.modules.group.entity.GroupParticipant;
import com.runb.api.modules.group.entity.GroupParticipantId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GroupParticipantRepository extends JpaRepository<GroupParticipant, GroupParticipantId> {
}
