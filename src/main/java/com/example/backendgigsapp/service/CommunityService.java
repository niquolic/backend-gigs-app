package com.example.backendgigsapp.service;

import com.example.backendgigsapp.dto.ArtistResponse;
import com.example.backendgigsapp.dto.ConcertResponse;
import com.example.backendgigsapp.dto.ConcertSummary;
import com.example.backendgigsapp.dto.ConcertsPageResponse;
import com.example.backendgigsapp.dto.VenueResponse;
import com.example.backendgigsapp.repository.CommunityRepository;
import com.example.backendgigsapp.repository.CommunityRepository.Selection;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Pages of an artist, a venue and a concert. An unknown name gets an empty page and not an error: the reader can
 * come from their own gig, and must not learn that a private profile has the same one.
 */
@Service
public class CommunityService {

    private static final int PAGE_SIZE = 10;
    private static final int TOP_BANDS = 5;
    private static final int ATTENDEE_LIMIT = 200;

    private final CommunityRepository communityRepository;

    public CommunityService(CommunityRepository communityRepository) {
        this.communityRepository = communityRepository;
    }

    public ArtistResponse getArtist(String name) {
        Selection selection = Selection.artist(name, StatsService.today());
        String knownName = communityRepository.findArtistName(selection);
        return new ArtistResponse(knownName == null ? name : knownName,
                communityRepository.findStats(selection), concerts(selection, 0));
    }

    public ConcertsPageResponse getArtistConcerts(String name, int page) {
        return concerts(Selection.artist(name, StatsService.today()), page);
    }

    public VenueResponse getVenue(String name, String city) {
        Selection selection = Selection.venue(name, city, StatsService.today());
        ConcertsPageResponse concerts = concerts(selection, 0);
        ConcertSummary latest = concerts.content().isEmpty() ? null : concerts.content().getFirst();
        return new VenueResponse(
                latest == null ? name : latest.venue(),
                latest == null ? city : latest.city(),
                latest == null ? null : latest.country(),
                communityRepository.findStats(selection),
                communityRepository.findTopBands(selection, TOP_BANDS),
                concerts);
    }

    public ConcertsPageResponse getVenueConcerts(String name, String city, int page) {
        return concerts(Selection.venue(name, city, StatsService.today()), page);
    }

    public ConcertResponse getConcert(LocalDate date, String venue, String city, UUID readerId) {
        Selection selection = Selection.concert(date, venue, city);
        return new ConcertResponse(
                communityRepository.findConcerts(selection, 0, 1).stream().findFirst().orElse(null),
                communityRepository.findAttendees(selection, readerId, ATTENDEE_LIMIT));
    }

    private ConcertsPageResponse concerts(Selection selection, int page) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index must not be negative.");
        }
        List<ConcertSummary> concerts = communityRepository.findConcerts(
                selection, (long) page * PAGE_SIZE, PAGE_SIZE + 1);
        boolean hasNext = concerts.size() > PAGE_SIZE;
        return new ConcertsPageResponse(hasNext ? List.copyOf(concerts.subList(0, PAGE_SIZE)) : concerts,
                page, PAGE_SIZE, hasNext);
    }
}
