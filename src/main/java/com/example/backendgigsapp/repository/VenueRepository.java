package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.entity.VenueEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface VenueRepository extends JpaRepository<VenueEntity, UUID> {

    Optional<VenueEntity> findByNameAndCityAndCountry(String name, String city, String country);

    /** Does nothing when the venue exists, even if another request creates it at the same time. */
    @Modifying
    @Query(value = "insert into venues (name, city, country) values (:name, :city, :country) on conflict do nothing",
            nativeQuery = true)
    void createIfMissing(String name, String city, String country);
}
