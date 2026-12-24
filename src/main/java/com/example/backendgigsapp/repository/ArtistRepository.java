package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.entity.ArtistEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface ArtistRepository extends JpaRepository<ArtistEntity, UUID> {

    Optional<ArtistEntity> findByName(String name);

    /** Does nothing when the artist exists, even if another request creates it at the same time. */
    @Modifying
    @Query(value = "insert into artists (name) values (:name) on conflict do nothing", nativeQuery = true)
    void createIfMissing(String name);
}
