package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.entity.ArtistEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ArtistRepository extends JpaRepository<ArtistEntity, UUID> {

    List<ArtistEntity> findByNameIn(Collection<String> names);

    /** Skips the artists that exist, even if another request creates them at the same time. */
    @Modifying
    @Query(value = "insert into artists (name) select name from unnest(:names) name order by name on conflict do nothing",
            nativeQuery = true)
    void createMissing(String[] names);
}
