package com.careeros.repository;

import com.careeros.entity.InterviewFeedback;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InterviewFeedbackRepository extends JpaRepository<InterviewFeedback, UUID> {
    Optional<InterviewFeedback> findByAnswerId(UUID answerId);
    List<InterviewFeedback> findByAnswerIdIn(List<UUID> answerIds);
}
