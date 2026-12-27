package com.example.backendgigsapp.repository;

import com.example.backendgigsapp.entity.VenueEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

/** The three arrays describe the same venues: the first name goes with the first city and country. */
public interface VenueRepository extends JpaRepository<VenueEntity, UUID> {

    @Query(value = """
            select v.* from venues v
            join unnest(:names, :cities, :countries) as p(name, city, country)
              on v.name = p.name and v.city = p.city and v.country = p.country
            """, nativeQuery = true)
    List<VenueEntity> findAllByPlaces(String[] names, String[] cities, String[] countries);

    /** Skips the venues that exist, even if another request creates them at the same time. */
    @Modifying
    @Query(value = """
            insert into venues (name, city, country)
            select p.name, p.city, p.country from unnest(:names, :cities, :countries) as p(name, city, country)
            order by p.name, p.city, p.country on conflict do nothing
            """, nativeQuery = true)
    void createMissing(String[] names, String[] cities, String[] countries);
}
