package com.example.backendgigsapp;

import com.example.backendgigsapp.dto.GigRequest;
import com.example.backendgigsapp.dto.GigResponse;
import com.example.backendgigsapp.repository.UserRepository;
import com.example.backendgigsapp.request.UserRequest;
import com.example.backendgigsapp.service.ConcertMapService;
import com.example.backendgigsapp.service.GigsService;
import com.example.backendgigsapp.service.StatsService;
import com.example.backendgigsapp.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class UserCacheIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired
    private GigsService gigsService;

    @Autowired
    private StatsService statsService;

    @Autowired
    private ConcertMapService concertMapService;

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Test
    void writesOnlyEvictTheEntriesOfTheirUser() {
        UUID userA = register("cache-a");
        UUID userB = register("cache-b");
        List<Function<UUID, Object>> reads = List.of(
                gigsService::getGigsByUserId,
                statsService::getGigStats,
                concertMapService::getMap,
                statsService::getCountryStatsOfUser,
                statsService::getGigsPerYearOfUser,
                statsService::getRatingStatsOfUser,
                user -> statsService.getStatsOfUser(user, 0),
                user -> statsService.getStatsOfUser(user, 1),
                user -> statsService.getCountryRankingOfUser(user, 0),
                user -> statsService.getVenueStatsOfUser(user, 0),
                user -> statsService.getVenueStatsOfUser(user, 1),
                user -> statsService.getYearStatsOfUser(user, 0),
                user -> statsService.getYearStatsOfUser(user, 1)
        );
        GigResponse gig = gigsService.addGig(gig(null, "Zenith"), userA);
        gigsService.addGig(gig(null, "Zenith"), userB);

        List<Runnable> writes = List.of(
                () -> gigsService.addGig(gig(null, "Splendid"), userA),
                () -> gigsService.editGig(gig(gig.id(), "Aeronef"), userA),
                () -> gigsService.deleteGig(gig.id(), userA)
        );
        for (Runnable write : writes) {
            List<Object> before = readAll(reads, userA);
            List<Object> other = readAll(reads, userB);
            assertAllSame(before, readAll(reads, userA));

            write.run();

            List<Object> after = readAll(reads, userA);
            for (int i = 0; i < before.size(); i++) {
                assertNotSame(before.get(i), after.get(i), "stale entry for read " + i);
            }
            assertAllSame(other, readAll(reads, userB));
        }

        assertEquals(List.of("Splendid"),
                gigsService.getGigsByUserId(userA).stream().map(GigResponse::venue).toList());
    }

    private UUID register(String login) {
        userService.register(new UserRequest(login, "correct-horse-123", null, null, null));
        return userRepository.findByLogin(login).orElseThrow().getId();
    }

    private List<Object> readAll(List<Function<UUID, Object>> reads, UUID user) {
        return reads.stream().map(read -> read.apply(user)).toList();
    }

    private void assertAllSame(List<Object> expected, List<Object> actual) {
        for (int i = 0; i < expected.size(); i++) {
            assertSame(expected.get(i), actual.get(i), "read " + i + " was not served from the cache");
        }
    }

    private GigRequest gig(String id, String venue) {
        return new GigRequest(id, List.of("Architects"), LocalDate.of(2026, 11, 10), "Lille", "France", venue, 35.0, 4.5, null);
    }
}
