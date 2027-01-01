package com.careeros.repository;

import com.careeros.entity.InterviewQuestion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.Collection;

public interface InterviewQuestionRepository extends JpaRepository<InterviewQuestion, UUID> {
    List<InterviewQuestion> findBySessionIdOrderBySequenceNumberAsc(UUID sessionId);
    Optional<InterviewQuestion> findByIdAndSessionId(UUID id, UUID sessionId);
    List<InterviewQuestion> findBySessionIdIn(Collection<UUID> sessionIds);
    long countBySessionId(UUID sessionId);
    Optional<InterviewQuestion> findFirstBySessionIdOrderBySequenceNumberDesc(UUID sessionId);
}
