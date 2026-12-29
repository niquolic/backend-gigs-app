package com.example.backendgigsapp.controller;

import com.example.backendgigsapp.dto.ConcertMapResponse;
import com.example.backendgigsapp.dto.Place;
import com.example.backendgigsapp.request.HomeRequest;
import com.example.backendgigsapp.request.PlaceChoiceRequest;
import com.example.backendgigsapp.service.ConcertMapService;
import com.example.backendgigsapp.service.SubscriptionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Map of the gigs. Reserved for subscribers, and each of them only sees their own. */
@RestController
@RequestMapping("/map")
public class ConcertMapController {

    private static final int LIMIT = 8;
    // A single letter would match too many cities.
    private static final int MIN_LENGTH = 2;
    private static final int MAX_LENGTH = 100;

    private final ConcertMapService mapService;
    private final SubscriptionService subscriptionService;

    public ConcertMapController(ConcertMapService mapService, SubscriptionService subscriptionService) {
        this.mapService = mapService;
        this.subscriptionService = subscriptionService;
    }

    @GetMapping
    public ConcertMapResponse getMap(@AuthenticationPrincipal UUID userId) {
        subscriptionService.requirePremium(userId);
        return mapService.getMap(userId);
    }

    @GetMapping("/cities")
    public List<Place> searchCities(@RequestParam String q, @AuthenticationPrincipal UUID userId) {
        subscriptionService.requirePremium(userId);
        String text = q.trim();
        return text.length() < MIN_LENGTH || text.length() > MAX_LENGTH ? List.of() : mapService.search(text, LIMIT);
    }

    @PutMapping("/home")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setHome(@Valid @RequestBody HomeRequest request, @AuthenticationPrincipal UUID userId) {
        subscriptionService.requirePremium(userId);
        mapService.setHome(userId, request.cityId());
    }

    /** Open to everyone: a former subscriber can still remove what they gave. */
    @DeleteMapping("/home")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeHome(@AuthenticationPrincipal UUID userId) {
        mapService.removeHome(userId);
    }

    @PutMapping("/places")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void choosePlace(@Valid @RequestBody PlaceChoiceRequest request, @AuthenticationPrincipal UUID userId) {
        subscriptionService.requirePremium(userId);
        mapService.choosePlace(userId, request.names(), request.cityId());
    }
}
