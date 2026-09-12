package com.careeros.repository;

import com.careeros.entity.KnowledgeChunk;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface KnowledgeChunkRepository extends JpaRepository<KnowledgeChunk, UUID> {
    Optional<KnowledgeChunk> findByContentHash(String contentHash);
}
