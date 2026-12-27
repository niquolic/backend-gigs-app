package com.example.backendgigsapp.service;

import com.example.backendgigsapp.dto.GigRequest;
import com.example.backendgigsapp.entity.ArtistEntity;
import com.example.backendgigsapp.entity.VenueEntity;
import com.example.backendgigsapp.repository.ArtistRepository;
import com.example.backendgigsapp.repository.VenueRepository;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Finds or creates the shared artists and venues of one or many gigs, with a fixed number of queries. */
@Service
public class GigNamesService {

    /** Names of the gigs, ready to be linked. */
    public record Names(Map<String, ArtistEntity> artists, Map<Place, VenueEntity> venues) {

        public List<ArtistEntity> artistsOf(GigRequest gig) {
            return gig.bands().stream().map(artists::get).toList();
        }

        public VenueEntity venueOf(GigRequest gig) {
            return venues.get(Place.of(gig));
        }
    }

    record Place(String name, String city, String country) {
        static Place of(GigRequest gig) {
            return new Place(gig.venue(), gig.city(), gig.country());
        }
    }

    private final ArtistRepository artistRepo;
    private final VenueRepository venueRepo;

    public GigNamesService(ArtistRepository artistRepo, VenueRepository venueRepo) {
        this.artistRepo = artistRepo;
        this.venueRepo = venueRepo;
    }

    // Always venues first, and names in the same order: two requests that create the same names
    // at the same time wait for each other instead of ending in a deadlock.
    public Names findOrCreate(Collection<GigRequest> gigs) {
        List<Place> places = gigs.stream().map(Place::of).distinct().toList();
        String[] names = places.stream().map(Place::name).toArray(String[]::new);
        String[] cities = places.stream().map(Place::city).toArray(String[]::new);
        String[] countries = places.stream().map(Place::country).toArray(String[]::new);
        venueRepo.createMissing(names, cities, countries);
        String[] bands = gigs.stream().flatMap(gig -> gig.bands().stream())
                .collect(Collectors.toCollection(TreeSet::new)).toArray(String[]::new);
        artistRepo.createMissing(bands);

        return new Names(
                artistRepo.findByNameIn(List.of(bands)).stream()
                        .collect(Collectors.toMap(ArtistEntity::getName, Function.identity())),
                venueRepo.findAllByPlaces(names, cities, countries).stream()
                        .collect(Collectors.toMap(
                                venue -> new Place(venue.getName(), venue.getCity(), venue.getCountry()),
                                Function.identity())));
    }
}
