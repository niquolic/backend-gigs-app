package com.example.backendgigsapp.controller;

import com.example.backendgigsapp.dto.KnownPlacesRequest;
import com.example.backendgigsapp.dto.KnownPlacesResponse;
import com.example.backendgigsapp.dto.VenueSuggestion;
import com.example.backendgigsapp.repository.SuggestionRepository;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.function.BiFunction;

/** Names entered by all users, to complete what someone is typing. Never says who entered them. */
@RestController
@RequestMapping("/suggestions")
public class SuggestionsController {

    private static final int LIMIT = 8;
    // A single letter would match almost everything.
    private static final int MIN_LENGTH = 2;
    private static final int MAX_LENGTH = 100;

    private final SuggestionRepository suggestions;

    public SuggestionsController(SuggestionRepository suggestions) {
        this.suggestions = suggestions;
    }

    @GetMapping("/artists")
    public List<String> artists(@RequestParam String q) {
        return search(q, suggestions::findArtists);
    }

    @GetMapping("/venues")
    public List<VenueSuggestion> venues(@RequestParam String q) {
        return search(q, suggestions::findVenues);
    }

    @GetMapping("/cities")
    public List<String> cities(@RequestParam String q) {
        return search(q, suggestions::findCities);
    }

    @GetMapping("/countries")
    public List<String> countries(@RequestParam String q) {
        return search(q, suggestions::findCountries);
    }

    /** Completes many places at once, for an import. */
    @PostMapping("/places")
    public KnownPlacesResponse places(@Valid @RequestBody KnownPlacesRequest request) {
        return new KnownPlacesResponse(
                suggestions.findKnownVenues(request.venues()), suggestions.findKnownCities(request.cities()));
    }

    private static <T> List<T> search(String q, BiFunction<String, Integer, List<T>> finder) {
        String text = q.trim();
        return text.length() < MIN_LENGTH || text.length() > MAX_LENGTH ? List.of() : finder.apply(text, LIMIT);
    }
}
