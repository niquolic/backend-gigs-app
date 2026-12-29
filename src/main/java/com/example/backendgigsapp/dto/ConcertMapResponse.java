package com.example.backendgigsapp.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Map of the past gigs of a member, only shown to them. The distances are in kilometres, as the crow flies, and null
 * without a home. An unplaced city is never guessed: it waits for the member to say which one it is.
 */
public record ConcertMapResponse(Place home, List<City> cities, List<Country> countries, List<Unplaced> unplaced,
                                 Long travelled) {

    /** name is the most used spelling of the member, and writtenAs has all of them. distance is one way. */
    public record City(Place place, String name, List<PlaceName> writtenAs, long gigs, LocalDate lastGig,
                       Long distance) {
    }

    public record Country(String code, long gigs) {
    }

    /** The candidates have the right name and country, the largest first. */
    public record Unplaced(PlaceName name, long gigs, Reason reason, List<Place> candidates) {
    }

    public enum Reason { NO_CITY, UNKNOWN_COUNTRY, UNKNOWN_CITY, SEVERAL_CITIES }
}
