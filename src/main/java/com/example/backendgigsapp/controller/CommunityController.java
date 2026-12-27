package com.example.backendgigsapp.controller;

import com.example.backendgigsapp.dto.ArtistResponse;
import com.example.backendgigsapp.dto.ConcertResponse;
import com.example.backendgigsapp.dto.ConcertsPageResponse;
import com.example.backendgigsapp.dto.VenueResponse;
import com.example.backendgigsapp.service.CommunityService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
public class CommunityController {

    private final CommunityService communityService;

    public CommunityController(CommunityService communityService) {
        this.communityService = communityService;
    }

    @GetMapping("/artists")
    public ArtistResponse getArtist(@RequestParam String name) {
        return communityService.getArtist(name);
    }

    @GetMapping("/artists/concerts")
    public ConcertsPageResponse getArtistConcerts(@RequestParam String name, @RequestParam int page) {
        return communityService.getArtistConcerts(name, page);
    }

    @GetMapping("/venues")
    public VenueResponse getVenue(@RequestParam String name, @RequestParam String city) {
        return communityService.getVenue(name, city);
    }

    @GetMapping("/venues/concerts")
    public ConcertsPageResponse getVenueConcerts(
            @RequestParam String name, @RequestParam String city, @RequestParam int page) {
        return communityService.getVenueConcerts(name, city, page);
    }

    @GetMapping("/concerts")
    public ConcertResponse getConcert(@RequestParam LocalDate date, @RequestParam String venue, @RequestParam String city,
                                      @AuthenticationPrincipal UUID userId) {
        return communityService.getConcert(date, venue, city, userId);
    }
}
