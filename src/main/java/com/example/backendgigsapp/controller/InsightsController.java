package com.example.backendgigsapp.controller;

import com.example.backendgigsapp.dto.InsightsResponse;
import com.example.backendgigsapp.dto.RecapResponse;
import com.example.backendgigsapp.service.InsightsService;
import com.example.backendgigsapp.service.SubscriptionService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Reserved for subscribers. */
@RestController
public class InsightsController {

    private final InsightsService insightsService;
    private final SubscriptionService subscriptionService;

    public InsightsController(InsightsService insightsService, SubscriptionService subscriptionService) {
        this.insightsService = insightsService;
        this.subscriptionService = subscriptionService;
    }

    @GetMapping("/insights")
    public InsightsResponse getInsights(@AuthenticationPrincipal UUID userId) {
        subscriptionService.requirePremium(userId);
        return insightsService.getInsights(userId);
    }

    @GetMapping("/recap")
    public RecapResponse getRecap(@RequestParam int year, @AuthenticationPrincipal UUID userId) {
        subscriptionService.requirePremium(userId);
        return insightsService.getRecap(userId, year);
    }
}
