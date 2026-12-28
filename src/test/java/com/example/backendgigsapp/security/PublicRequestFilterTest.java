package com.example.backendgigsapp.security;

import com.example.backendgigsapp.config.WebProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.util.unit.DataSize;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PublicRequestFilterTest {

    private static final String SECRET = "shared-secret";

    private PublicRequestFilter filter;

    @BeforeEach
    void start() {
        filter = filterWith(SECRET);
    }

    @Test
    void countsEachVisitorOfTheWebsite() throws Exception {
        assertEquals(200, visit("/login", SECRET, "203.0.113.1"));
        assertEquals(200, visit("/login", SECRET, "203.0.113.1"));
        assertEquals(429, visit("/login", SECRET, "203.0.113.1"));
        assertEquals(200, visit("/login", SECRET, "203.0.113.2"));
        assertEquals(200, visit("/register", SECRET, "203.0.113.1"));
    }

    @Test
    void doesNotBelieveAnAddressWithoutTheSecret() throws Exception {
        assertEquals(200, visit("/login", "wrong", "203.0.113.1"));
        assertEquals(200, visit("/login", null, "203.0.113.2"));
        // The three come from the address that Cloud Run saw.
        assertEquals(429, visit("/login", null, "203.0.113.3"));
    }

    @Test
    void countsAWholeIpv6NetworkAsOne() throws Exception {
        assertEquals(200, visit("/login", SECRET, "2001:db8:1:2::1"));
        assertEquals(200, visit("/login", SECRET, "2001:db8:1:2::2"));
        assertEquals(429, visit("/login", SECRET, "2001:db8:1:2:ffff::3"));
        assertEquals(200, visit("/login", SECRET, "2001:db8:1:3::1"));
    }

    @Test
    void neverCountsStripeNorTheRoutesWithASession() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertEquals(200, visit(PublicRequestFilter.STRIPE_ROUTE, null, null));
            assertEquals(200, visit("/feed", null, null));
        }
    }

    @Test
    void doesNotCountWithoutASecret() throws Exception {
        filter = filterWith("");
        for (int i = 0; i < 5; i++) {
            assertEquals(200, visit("/login", null, null));
        }
    }

    @Test
    void stopsReadingABodyThatIsTooLarge() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/login");
        request.setContent(new byte[11]);
        assertThrows(IOException.class, () -> new LimitedRequest(request, 10).getInputStream().readAllBytes());
        assertDoesNotThrow(() -> new LimitedRequest(request, 11).getInputStream().readAllBytes());
    }

    private int visit(String route, String secret, String address) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", route);
        request.setServletPath(route);
        request.addHeader("X-Forwarded-For", "10.9.8." + System.nanoTime() % 200 + ", 198.51.100.7");
        if (secret != null) {
            request.addHeader("X-Proxy-Secret", secret);
        }
        if (address != null) {
            request.addHeader("X-Visitor-Address", address);
        }
        return send(request);
    }

    private int send(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }

    private static PublicRequestFilter filterWith(String secret) {
        return new PublicRequestFilter(new WebProperties(List.of(), secret, 2, Duration.ofMinutes(15), DataSize.ofMegabytes(1)));
    }
}
