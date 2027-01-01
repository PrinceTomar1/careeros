package com.careeros.repository;

import com.careeros.entity.InterviewAnswer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;
import java.util.Collection;
import java.util.List;

public interface InterviewAnswerRepository extends JpaRepository<InterviewAnswer, UUID> {
    Optional<InterviewAnswer> findByQuestionId(UUID questionId);
    List<InterviewAnswer> findByQuestionIdIn(Collection<UUID> questionIds);
}
