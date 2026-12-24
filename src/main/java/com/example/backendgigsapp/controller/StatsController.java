package com.example.backendgigsapp.controller;

import com.example.backendgigsapp.dto.BandStatsPageResponse;
import com.example.backendgigsapp.dto.GigStatsResponse;
import com.example.backendgigsapp.dto.VenueStatsPageResponse;
import com.example.backendgigsapp.dto.YearStatsPageResponse;
import com.example.backendgigsapp.dto.CountryStat;
import com.example.backendgigsapp.service.StatsService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    @GetMapping("/getStatsOfUser")
    public BandStatsPageResponse getStatsOfUser(
            @RequestParam(defaultValue = "0") int page,
            @AuthenticationPrincipal UUID userId) {
        return statsService.getStatsOfUser(userId, page);
    }

    @GetMapping("/getGigStats")
    public GigStatsResponse getGigStats(@AuthenticationPrincipal UUID userId) {
        return statsService.getGigStats(userId);
    }

    @GetMapping("/getCountryStatsOfUser")
    public List<CountryStat> getCountryStatsOfUser(@AuthenticationPrincipal UUID userId) {
        return statsService.getCountryStatsOfUser(userId);
    }

    @GetMapping("/getVenueStatsOfUser")
    public VenueStatsPageResponse getVenueStatsOfUser(
            @RequestParam(defaultValue = "0") int page,
            @AuthenticationPrincipal UUID userId) {
        return statsService.getVenueStatsOfUser(userId, page);
    }

    @GetMapping("/getYearStatsOfUser")
    public YearStatsPageResponse getYearStatsOfUser(
            @RequestParam(defaultValue = "0") int page,
            @AuthenticationPrincipal UUID userId) {
        return statsService.getYearStatsOfUser(userId, page);
    }
}
