package com.example.backendgigsapp.service;

import com.example.backendgigsapp.dto.GigRequest;
import com.example.backendgigsapp.dto.GigResponse;
import com.example.backendgigsapp.entity.ArtistEntity;
import com.example.backendgigsapp.entity.GigsEntity;
import com.example.backendgigsapp.entity.VenueEntity;
import com.example.backendgigsapp.mapper.GigMapper;
import com.example.backendgigsapp.repository.ArtistRepository;
import com.example.backendgigsapp.repository.GigsRepository;
import com.example.backendgigsapp.repository.PopularityRepository;
import com.example.backendgigsapp.repository.VenueRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class GigsService {

    private final GigsRepository gigsRepo;
    private final ArtistRepository artistRepo;
    private final VenueRepository venueRepo;
    private final PopularityRepository popularityRepo;
    private final GigMapper gigMapper;
    private final UserCacheService userCacheService;
    // Explicit transactions: the cache must be cleared after the commit. Clearing it earlier would
    // let a concurrent read put the old data back.
    private final TransactionTemplate transaction;

    public GigsService(GigsRepository gigsRepo, ArtistRepository artistRepo, VenueRepository venueRepo,
                       PopularityRepository popularityRepo, GigMapper gigMapper, UserCacheService userCacheService,
                       TransactionTemplate transaction) {
        this.gigsRepo = gigsRepo;
        this.artistRepo = artistRepo;
        this.venueRepo = venueRepo;
        this.popularityRepo = popularityRepo;
        this.gigMapper = gigMapper;
        this.userCacheService = userCacheService;
        this.transaction = transaction;
    }

    @Cacheable(cacheNames = "gigs", key = "#p0")
    public List<GigResponse> getGigsByUserId(UUID userId) {
        return gigMapper.toResponses(gigsRepo.findByUserIdOrderByDateDescIdAsc(userId));
    }

    public GigResponse getGigById(String id, UUID userId) {
        return gigMapper.toResponse(getOwnedGig(id, userId));
    }

    public GigResponse addGig(GigRequest request, UUID userId) {
        GigResponse response = transaction.execute(status -> {
            // The ID and the owner never come from the request.
            GigsEntity gig = new GigsEntity();
            gig.setUserId(userId);
            apply(request, gig);
            GigsEntity saved = gigsRepo.saveAndFlush(gig);
            popularityRepo.refresh(artistIds(saved), List.of(saved.getVenue().getId()));
            return gigMapper.toResponse(saved);
        });
        userCacheService.evictUser(userId);
        return response;
    }

    public void deleteGig(String id, UUID userId) {
        transaction.executeWithoutResult(status -> {
            GigsEntity gig = getOwnedGig(id, userId);
            List<UUID> artistIds = artistIds(gig);
            UUID venueId = gig.getVenue().getId();
            gigsRepo.delete(gig);
            gigsRepo.flush();
            popularityRepo.refresh(artistIds, List.of(venueId));
        });
        userCacheService.evictUser(userId);
    }

    public GigResponse editGig(GigRequest request, UUID userId) {
        if (request.id() == null || request.id().isBlank()) {
            throw new IllegalArgumentException("A gig ID is required.");
        }
        GigResponse response = transaction.execute(status -> {
            GigsEntity gig = getOwnedGig(request.id(), userId);
            // Names that this gig no longer uses must be counted again too.
            Set<UUID> artistIds = new HashSet<>(artistIds(gig));
            Set<UUID> venueIds = new HashSet<>(Set.of(gig.getVenue().getId()));
            apply(request, gig);
            gigsRepo.flush();
            artistIds.addAll(artistIds(gig));
            venueIds.add(gig.getVenue().getId());
            popularityRepo.refresh(artistIds, venueIds);
            return gigMapper.toResponse(gig);
        });
        userCacheService.evictUser(userId);
        return response;
    }

    private void apply(GigRequest request, GigsEntity gig) {
        gig.setDate(request.date());
        gig.setPrice(request.price() == null ? null
                : BigDecimal.valueOf(request.price()).setScale(2, RoundingMode.HALF_UP));
        gig.setRating(request.rating() == null ? null : BigDecimal.valueOf(request.rating()));
        gig.setReview(request.review() == null || request.review().isBlank() ? null : request.review().trim());
        gig.setVenue(findOrCreateVenue(request.venue(), request.city(), request.country()));
        gig.setArtists(new ArrayList<>(request.bands().stream().map(this::findOrCreateArtist).toList()));
    }

    private static List<UUID> artistIds(GigsEntity gig) {
        return gig.getArtists().stream().map(ArtistEntity::getId).toList();
    }

    private ArtistEntity findOrCreateArtist(String name) {
        return artistRepo.findByName(name).orElseGet(() -> {
            artistRepo.createIfMissing(name);
            return artistRepo.findByName(name).orElseThrow();
        });
    }

    private VenueEntity findOrCreateVenue(String name, String city, String country) {
        return venueRepo.findByNameAndCityAndCountry(name, city, country).orElseGet(() -> {
            venueRepo.createIfMissing(name, city, country);
            return venueRepo.findByNameAndCityAndCountry(name, city, country).orElseThrow();
        });
    }

    private GigsEntity getOwnedGig(String id, UUID userId) {
        // Same answer for a missing gig and for another user's gig: do not disclose that it exists.
        return parseId(id)
                .flatMap(gigId -> gigsRepo.findByIdAndUserId(gigId, userId))
                .orElseThrow(() -> new NoSuchElementException("Gig not found."));
    }

    private Optional<UUID> parseId(String id) {
        try {
            return Optional.of(UUID.fromString(id));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
