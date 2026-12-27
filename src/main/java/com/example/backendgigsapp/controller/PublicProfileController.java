package com.example.backendgigsapp.controller;

import com.example.backendgigsapp.dto.PublicGigsPageResponse;
import com.example.backendgigsapp.dto.PublicProfileResponse;
import com.example.backendgigsapp.service.PublicProfileService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Readable by any logged-in user, never by strangers. */
@RestController
public class PublicProfileController {

    private final PublicProfileService publicProfileService;

    public PublicProfileController(PublicProfileService publicProfileService) {
        this.publicProfileService = publicProfileService;
    }

    @GetMapping("/profiles")
    public PublicProfileResponse getProfile(@RequestParam String login, @AuthenticationPrincipal UUID userId) {
        return publicProfileService.getProfile(login, userId);
    }

    @GetMapping("/profiles/gigs")
    public PublicGigsPageResponse getPastGigs(@RequestParam String login, @RequestParam(defaultValue = "0") int page) {
        return publicProfileService.getPastGigs(login, page);
    }
}
