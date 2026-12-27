package com.example.backendgigsapp.service;

import com.example.backendgigsapp.dto.GigRequest;
import com.example.backendgigsapp.dto.GigResponse;
import com.example.backendgigsapp.entity.ArtistEntity;
import com.example.backendgigsapp.entity.GigsEntity;
import com.example.backendgigsapp.mapper.GigMapper;
import com.example.backendgigsapp.repository.GigsRepository;
import com.example.backendgigsapp.repository.PopularityRepository;
import com.example.backendgigsapp.service.GigNamesService.Names;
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
import java.util.stream.Collectors;

@Service
public class GigsService {

    private final GigsRepository gigsRepo;
    private final GigNamesService gigNamesService;
    private final PopularityRepository popularityRepo;
    private final GigMapper gigMapper;
    private final UserCacheService userCacheService;
    // Explicit transactions: the cache must be cleared after the commit. Clearing it earlier would
    // let a concurrent read put the old data back.
    private final TransactionTemplate transaction;

    public GigsService(GigsRepository gigsRepo, GigNamesService gigNamesService,
                       PopularityRepository popularityRepo, GigMapper gigMapper, UserCacheService userCacheService,
                       TransactionTemplate transaction) {
        this.gigsRepo = gigsRepo;
        this.gigNamesService = gigNamesService;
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
        GigResponse response = transaction.execute(status ->
                gigMapper.toResponse(create(List.of(request), userId, null).getFirst()));
        userCacheService.evictUser(userId);
        return response;
    }

    public void deleteGig(String id, UUID userId) {
        transaction.executeWithoutResult(status -> delete(List.of(getOwnedGig(id, userId))));
        userCacheService.evictUser(userId);
    }

    /** To call in a transaction, then clear the cache of the user. */
    List<GigsEntity> create(List<GigRequest> requests, UUID userId, UUID importId) {
        Names names = gigNamesService.findOrCreate(requests);
        List<GigsEntity> gigs = requests.stream().map(request -> {
            // The ID and the owner never come from the request.
            GigsEntity gig = new GigsEntity();
            gig.setUserId(userId);
            gig.setImportId(importId);
            apply(request, names, gig);
            return gig;
        }).toList();
        gigsRepo.saveAllAndFlush(gigs);
        popularityRepo.refresh(artistIds(gigs), venueIds(gigs));
        return gigs;
    }

    /** To call in a transaction, then clear the cache of the user. */
    void delete(List<GigsEntity> gigs) {
        Set<UUID> artistIds = artistIds(gigs);
        Set<UUID> venueIds = venueIds(gigs);
        gigsRepo.deleteAll(gigs);
        gigsRepo.flush();
        popularityRepo.refresh(artistIds, venueIds);
    }

    public GigResponse editGig(GigRequest request, UUID userId) {
        if (request.id() == null || request.id().isBlank()) {
            throw new IllegalArgumentException("A gig ID is required.");
        }
        GigResponse response = transaction.execute(status -> {
            GigsEntity gig = getOwnedGig(request.id(), userId);
            // Names that this gig no longer uses must be counted again too.
            Set<UUID> artistIds = artistIds(List.of(gig));
            Set<UUID> venueIds = venueIds(List.of(gig));
            apply(request, gigNamesService.findOrCreate(List.of(request)), gig);
            gigsRepo.flush();
            artistIds.addAll(artistIds(List.of(gig)));
            venueIds.addAll(venueIds(List.of(gig)));
            popularityRepo.refresh(artistIds, venueIds);
            return gigMapper.toResponse(gig);
        });
        userCacheService.evictUser(userId);
        return response;
    }

    private void apply(GigRequest request, Names names, GigsEntity gig) {
        gig.setDate(request.date());
        gig.setPrice(request.price() == null ? null
                : BigDecimal.valueOf(request.price()).setScale(2, RoundingMode.HALF_UP));
        gig.setRating(request.rating() == null ? null : BigDecimal.valueOf(request.rating()));
        gig.setReview(request.review() == null || request.review().isBlank() ? null : request.review().trim());
        gig.setVenue(names.venueOf(request));
        gig.setArtists(new ArrayList<>(names.artistsOf(request)));
    }

    private static Set<UUID> artistIds(List<GigsEntity> gigs) {
        return gigs.stream().flatMap(gig -> gig.getArtists().stream()).map(ArtistEntity::getId)
                .collect(Collectors.toCollection(HashSet::new));
    }

    private static Set<UUID> venueIds(List<GigsEntity> gigs) {
        return gigs.stream().map(gig -> gig.getVenue().getId()).collect(Collectors.toCollection(HashSet::new));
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
