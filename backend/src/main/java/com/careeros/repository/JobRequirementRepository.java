package com.careeros.repository;

import com.careeros.entity.JobRequirement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;
import java.util.Collection;

public interface JobRequirementRepository extends JpaRepository<JobRequirement, UUID> {
    List<JobRequirement> findByJobId(UUID jobId);
    List<JobRequirement> findByJobIdIn(Collection<UUID> jobIds);
}
