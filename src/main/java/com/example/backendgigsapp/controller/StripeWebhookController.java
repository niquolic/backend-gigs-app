package com.example.backendgigsapp.controller;

import com.example.backendgigsapp.service.SubscriptionService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/** Messages sent by Stripe: a renewal, a failed payment, a cancellation. The signature stands for a session. */
@RestController
public class StripeWebhookController {

    private final SubscriptionService subscriptionService;

    public StripeWebhookController(SubscriptionService subscriptionService) {
        this.subscriptionService = subscriptionService;
    }

    /** The signature covers the exact bytes: the body must not be read as an object first. */
    @PostMapping("/stripe/webhook")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receive(@RequestBody byte[] payload,
                        @RequestHeader(name = "Stripe-Signature", defaultValue = "") String signature) {
        subscriptionService.receive(new String(payload, StandardCharsets.UTF_8), signature);
    }
}
