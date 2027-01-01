package com.careeros.repository;

import com.careeros.entity.InterviewSessionReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;
import java.util.Collection;
import java.util.List;

public interface InterviewSessionReportRepository extends JpaRepository<InterviewSessionReport, UUID> {
    Optional<InterviewSessionReport> findBySessionId(UUID sessionId);
    List<InterviewSessionReport> findBySessionIdIn(Collection<UUID> sessionIds);
}
