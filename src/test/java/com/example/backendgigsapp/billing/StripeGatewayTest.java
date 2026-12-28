package com.example.backendgigsapp.billing;

import com.stripe.exception.InvalidRequestException;
import com.stripe.model.StripeError;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StripeGatewayTest {

    @Test
    void logsTheReasonWithoutPrivateData() {
        assertEquals("`custom_text` cannot be used", reasonOf("`custom_text` cannot be used"));
        assertEquals("Invalid email address: [hidden]", reasonOf("Invalid email address: fan@example.com"));
        assertEquals("Invalid API Key provided: [hidden]", reasonOf("Invalid API Key provided: sk_test_abc***xyz"));
    }

    private static String reasonOf(String message) {
        StripeError error = new StripeError();
        error.setMessage(message);
        InvalidRequestException exception = new InvalidRequestException(message, null, "req_1", null, 400, null);
        exception.setStripeError(error);
        return StripeGateway.reasonOf(exception);
    }
}
