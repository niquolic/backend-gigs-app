package com.example.backendgigsapp.controller;

import com.example.backendgigsapp.billing.BillingLimiter;
import com.example.backendgigsapp.exception.ApiException;
import org.springframework.http.HttpStatus;
import com.example.backendgigsapp.dto.RedirectResponse;
import com.example.backendgigsapp.dto.SubscriptionResponse;
import com.example.backendgigsapp.dto.WithdrawalResponse;
import com.example.backendgigsapp.request.CheckoutRequest;
import com.example.backendgigsapp.request.WithdrawalRequest;
import com.example.backendgigsapp.service.SubscriptionService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class SubscriptionController {

    private final SubscriptionService subscriptionService;
    private final BillingLimiter limiter;

    public SubscriptionController(SubscriptionService subscriptionService, BillingLimiter limiter) {
        this.subscriptionService = subscriptionService;
        this.limiter = limiter;
    }

    /** Every POST of this controller calls Stripe. */
    private void count(UUID userId) {
        if (!limiter.tryAcquire(userId.toString())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS", "Too many requests.");
        }
    }

    @GetMapping("/subscription")
    public SubscriptionResponse get(@AuthenticationPrincipal UUID userId) {
        return subscriptionService.get(userId);
    }

    @PostMapping("/subscription/refresh")
    public SubscriptionResponse refresh(@AuthenticationPrincipal UUID userId) {
        count(userId);
        return subscriptionService.refresh(userId);
    }

    @PostMapping("/subscription/checkout")
    public RedirectResponse checkout(@Valid @RequestBody CheckoutRequest request, @AuthenticationPrincipal UUID userId) {
        count(userId);
        return new RedirectResponse(subscriptionService.startCheckout(userId, request.plan(), request.currency()));
    }

    @PostMapping("/subscription/portal")
    public RedirectResponse portal(@AuthenticationPrincipal UUID userId) {
        count(userId);
        return new RedirectResponse(subscriptionService.openPortal(userId));
    }

    @PostMapping("/subscription/cancel")
    public SubscriptionResponse cancel(@AuthenticationPrincipal UUID userId) {
        count(userId);
        return subscriptionService.cancel(userId);
    }

    @PostMapping("/subscription/resume")
    public SubscriptionResponse resume(@AuthenticationPrincipal UUID userId) {
        count(userId);
        return subscriptionService.resume(userId);
    }

    @PostMapping("/subscription/withdraw")
    public WithdrawalResponse withdraw(@Valid @RequestBody WithdrawalRequest request,
                                       @AuthenticationPrincipal UUID userId) {
        count(userId);
        return subscriptionService.withdraw(userId, request.name().strip(), request.email());
    }
}
