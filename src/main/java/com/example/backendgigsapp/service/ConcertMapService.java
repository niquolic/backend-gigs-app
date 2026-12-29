package com.example.backendgigsapp.service;

import com.example.backendgigsapp.dto.ConcertMapResponse;
import com.example.backendgigsapp.dto.ConcertMapResponse.City;
import com.example.backendgigsapp.dto.ConcertMapResponse.Country;
import com.example.backendgigsapp.dto.ConcertMapResponse.Reason;
import com.example.backendgigsapp.dto.ConcertMapResponse.Unplaced;
import com.example.backendgigsapp.dto.Place;
import com.example.backendgigsapp.dto.PlaceName;
import com.example.backendgigsapp.exception.ApiException;
import com.example.backendgigsapp.repository.PlaceRepository;
import com.example.backendgigsapp.repository.PlaceRepository.Candidate;
import com.example.backendgigsapp.repository.PlaceRepository.Key;
import com.example.backendgigsapp.repository.PlaceRepository.Visit;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Map of the subscription. The access is checked by the controller: a cached answer skips this code. */
@Service
public class ConcertMapService {

    private static final double EARTH_RADIUS_KM = 6371;
    /** A city is only chosen alone when it is this many times more likely than the next one of the same name. */
    private static final int CLEAR_LEAD = 10;
    private static final int MAX_CANDIDATES = 8;

    private final PlaceRepository repository;
    private final UserCacheService userCacheService;

    public ConcertMapService(PlaceRepository repository, UserCacheService userCacheService) {
        this.repository = repository;
        this.userCacheService = userCacheService;
    }

    @Cacheable(cacheNames = "maps", key = StatsService.DAY_KEY)
    public ConcertMapResponse getMap(UUID userId) {
        List<Visit> visits = repository.findVisits(userId, StatsService.today());
        Set<Key> keys = visits.stream().map(Visit::key).collect(Collectors.toSet());
        Map<String, String> countryCodes = repository.findCountryCodes(keys);
        Map<Key, List<Candidate>> candidates = repository.findCandidates(keys);
        Map<Key, Place> places = findPlaces(candidates, repository.findChoices(userId));
        Place home = repository.findHome(userId).orElse(null);

        List<City> cities = new ArrayList<>();
        List<Unplaced> unplaced = new ArrayList<>();
        Map<String, Long> countries = new HashMap<>();
        double travelled = 0;
        // Two spellings of a city make one place on the map.
        for (List<Visit> group : groupBy(visits, visit -> places.containsKey(visit.key()) ? places.get(visit.key()).id() : visit.key())) {
            Key key = group.getFirst().key();
            Place place = places.get(key);
            long gigs = group.stream().mapToLong(Visit::gigs).sum();
            String countryCode = place != null ? place.countryCode() : countryCodes.get(key.country());
            if (countryCode != null) {
                countries.merge(countryCode, gigs, Long::sum);
            }
            if (place == null) {
                unplaced.add(new Unplaced(mostUsedName(group), gigs, reasonOf(key, countryCode, candidates),
                        candidates.getOrDefault(key, List.of()).stream().map(Candidate::place).limit(MAX_CANDIDATES).toList()));
                continue;
            }
            Double distance = home == null ? null : distance(home, place);
            if (distance != null) {
                travelled += 2 * distance * countTrips(group);
            }
            cities.add(new City(place, mostUsedName(group).city(), group.stream().map(Visit::name).distinct().toList(), gigs,
                    group.getLast().date(), distance == null ? null : Math.round(distance)));
        }
        cities.sort(Comparator.comparingLong(City::gigs).reversed().thenComparing(City::name));
        unplaced.sort(Comparator.comparingLong(Unplaced::gigs).reversed());
        return new ConcertMapResponse(home, cities,
                countries.entrySet().stream().map(entry -> new Country(entry.getKey(), entry.getValue()))
                        .sorted(Comparator.comparingLong(Country::gigs).reversed().thenComparing(Country::code)).toList(),
                unplaced, home == null ? null : Math.round(travelled));
    }

    public List<Place> search(String text, int limit) {
        return repository.search(text, limit);
    }

    public void setHome(UUID userId, int cityId) {
        requireCity(cityId);
        repository.saveHome(userId, cityId);
        userCacheService.evictUser(userId);
    }

    public void removeHome(UUID userId) {
        repository.deleteHome(userId);
        userCacheService.evictUser(userId);
    }

    public void choosePlace(UUID userId, List<PlaceName> names, int cityId) {
        requireCity(cityId);
        repository.saveChoice(userId, names, cityId);
        userCacheService.evictUser(userId);
    }

    private void requireCity(int cityId) {
        if (!repository.exists(cityId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CITY_NOT_FOUND", "This city is not in the list.");
        }
    }

    /** What the member said, else the only likely city. */
    private static Map<Key, Place> findPlaces(Map<Key, List<Candidate>> candidates, Map<Key, Place> choices) {
        Map<Key, Place> places = new HashMap<>();
        candidates.forEach((key, found) -> {
            if (found.size() == 1 || found.get(0).weight() >= CLEAR_LEAD * found.get(1).weight()) {
                places.put(key, found.getFirst().place());
            }
        });
        places.putAll(choices);
        return places;
    }

    private static Reason reasonOf(Key key, String countryCode, Map<Key, List<Candidate>> candidates) {
        if (key.city().isEmpty() || key.country().isEmpty()) {
            return Reason.NO_CITY;
        }
        if (countryCode == null) {
            return Reason.UNKNOWN_COUNTRY;
        }
        return candidates.containsKey(key) ? Reason.SEVERAL_CITIES : Reason.UNKNOWN_CITY;
    }

    /** One trip for each run of consecutive days, such as a festival. */
    private static int countTrips(List<Visit> visits) {
        int trips = 0;
        LocalDate previous = null;
        for (LocalDate day : visits.stream().map(Visit::date).collect(Collectors.toCollection(TreeSet::new))) {
            if (previous == null || !day.equals(previous.plusDays(1))) {
                trips++;
            }
            previous = day;
        }
        return trips;
    }

    /** The latest one when two are used as often. */
    private static PlaceName mostUsedName(List<Visit> visits) {
        Map<PlaceName, Long> uses = visits.stream().collect(Collectors.groupingBy(Visit::name, Collectors.summingLong(Visit::gigs)));
        return visits.reversed().stream().map(Visit::name).max(Comparator.comparingLong(uses::get)).orElseThrow();
    }

    /** Great-circle distance in kilometres (haversine formula). */
    static double distance(Place from, Place to) {
        double latitude = Math.toRadians(to.latitude() - from.latitude());
        double longitude = Math.toRadians(to.longitude() - from.longitude());
        double chord = Math.pow(Math.sin(latitude / 2), 2)
                + Math.cos(Math.toRadians(from.latitude())) * Math.cos(Math.toRadians(to.latitude())) * Math.pow(Math.sin(longitude / 2), 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1, Math.sqrt(chord)));
    }

    private static <T> Iterable<List<T>> groupBy(List<T> items, Function<T, Object> key) {
        return items.stream().collect(Collectors.groupingBy(key)).values();
    }
}
