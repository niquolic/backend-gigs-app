package com.example.backendgigsapp;

import com.example.backendgigsapp.dto.GigRequest;
import com.example.backendgigsapp.dto.GigResponse;
import com.example.backendgigsapp.service.GigsService;
import com.example.backendgigsapp.service.StatsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class UserCacheIntegrationTest extends AbstractMongoIntegrationTest {

    @Autowired
    private GigsService gigsService;

    @Autowired
    private StatsService statsService;

    @Test
    void writesOnlyEvictTheEntriesOfTheirUser() {
        List<Function<String, Object>> reads = List.of(
                gigsService::getGigsByUserId,
                statsService::getGigStats,
                statsService::getCountryStatsOfUser,
                user -> statsService.getStatsOfUser(user, 0),
                user -> statsService.getStatsOfUser(user, 1),
                user -> statsService.getVenueStatsOfUser(user, 0),
                user -> statsService.getVenueStatsOfUser(user, 1),
                user -> statsService.getYearStatsOfUser(user, 0),
                user -> statsService.getYearStatsOfUser(user, 1)
        );
        GigResponse gig = gigsService.addGig(gig(null, "Zenith"), "cache-a");
        gigsService.addGig(gig(null, "Zenith"), "cache-b");

        List<Runnable> writes = List.of(
                () -> gigsService.addGig(gig(null, "Splendid"), "cache-a"),
                () -> gigsService.editGig(gig(gig.id(), "Aeronef"), "cache-a"),
                () -> gigsService.deleteGig(gig.id(), "cache-a")
        );
        for (Runnable write : writes) {
            List<Object> before = readAll(reads, "cache-a");
            List<Object> other = readAll(reads, "cache-b");
            assertAllSame(before, readAll(reads, "cache-a"));

            write.run();

            List<Object> after = readAll(reads, "cache-a");
            for (int i = 0; i < before.size(); i++) {
                assertNotSame(before.get(i), after.get(i), "stale entry for read " + i);
            }
            assertAllSame(other, readAll(reads, "cache-b"));
        }

        assertEquals(List.of("Splendid"),
                gigsService.getGigsByUserId("cache-a").stream().map(GigResponse::venue).toList());

        // Leave the shared test database empty for the other scenarios.
        for (String user : List.of("cache-a", "cache-b")) {
            gigsService.getGigsByUserId(user).forEach(g -> gigsService.deleteGig(g.id(), user));
        }
    }

    private List<Object> readAll(List<Function<String, Object>> reads, String user) {
        return reads.stream().map(read -> read.apply(user)).toList();
    }

    private void assertAllSame(List<Object> expected, List<Object> actual) {
        for (int i = 0; i < expected.size(); i++) {
            assertSame(expected.get(i), actual.get(i), "read " + i + " was not served from the cache");
        }
    }

    private GigRequest gig(String id, String venue) {
        return new GigRequest(id, List.of("Architects"), LocalDate.of(2026, 11, 10), "Lille", "France", venue, 35.0);
    }
}
