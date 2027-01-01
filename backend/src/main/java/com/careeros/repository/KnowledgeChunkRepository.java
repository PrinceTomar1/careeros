package com.careeros.repository;

import com.careeros.entity.KnowledgeChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface KnowledgeChunkRepository extends JpaRepository<KnowledgeChunk, UUID> {
    @Query("select k.contentHash from KnowledgeChunk k")
    List<String> findAllContentHashes();
}
