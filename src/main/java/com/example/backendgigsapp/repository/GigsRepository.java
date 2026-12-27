package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.entity.GigsEntity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Every read is filtered by owner, so that a gig can never be loaded for another user. */
public interface GigsRepository extends JpaRepository<GigsEntity, UUID> {

    @EntityGraph(attributePaths = {"artists", "venue"})
    List<GigsEntity> findByUserIdOrderByDateDescIdAsc(UUID userId);

    @EntityGraph(attributePaths = {"artists", "venue"})
    Optional<GigsEntity> findByIdAndUserId(UUID id, UUID userId);

    @EntityGraph(attributePaths = {"artists", "venue"})
    List<GigsEntity> findByUserIdAndImportId(UUID userId, UUID importId);

    int countByUserIdAndImportId(UUID userId, UUID importId);
}
