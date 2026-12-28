package com.example.backendgigsapp.security;

import com.example.backendgigsapp.config.WebProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Set;

/**
 * Protects the routes that work without a session: the size of a request, then the number of requests from one
 * address. The limits by login and by email address do not stop someone who tries a new one each time.
 */
@Component
public class PublicRequestFilter extends OncePerRequestFilter {

    /** The messages of Stripe are not counted: their signature is checked instead. */
    static final String STRIPE_ROUTE = "/stripe/webhook";
    static final Set<String> VISITOR_ROUTES =
            Set.of("/login", "/register", "/email/confirm", "/password/forgot", "/password/reset");

    private static final Logger logger = LoggerFactory.getLogger(PublicRequestFilter.class);
    private static final String SECRET_HEADER = "X-Proxy-Secret";
    private static final String ADDRESS_HEADER = "X-Visitor-Address";
    /** Providers give a whole /64 to each customer. */
    private static final int IPV6_NETWORK_BYTES = 8;

    private final WebProperties properties;
    private final AddressLimiter limiter;

    public PublicRequestFilter(WebProperties properties) {
        this.properties = properties;
        this.limiter = new AddressLimiter(properties);
        if (properties.proxySecret().isBlank()) {
            logger.warn("PROXY_SECRET is empty: requests are not limited by visitor. See README.md.");
        }
    }

    private static final class AddressLimiter extends RateLimiter {
        private AddressLimiter(WebProperties properties) {
            super(properties.maxPublicRequests(), properties.publicRequestsWindow());
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String route = request.getServletPath();
        return !VISITOR_ROUTES.contains(route) && !STRIPE_ROUTE.equals(route);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        long maxBytes = properties.maxPublicBody().toBytes();
        if (request.getContentLengthLong() > maxBytes) {
            refuse(response, HttpStatus.CONTENT_TOO_LARGE, "REQUEST_TOO_LARGE");
        } else if (VISITOR_ROUTES.contains(request.getServletPath()) && !properties.proxySecret().isBlank()
                && !limiter.tryAcquire(request.getServletPath() + " " + visitorOf(request))) {
            refuse(response, HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS");
        } else {
            filterChain.doFilter(new LimitedRequest(request, maxBytes), response);
        }
    }

    private String visitorOf(HttpServletRequest request) {
        String secret = request.getHeader(SECRET_HEADER);
        boolean fromWebsite = secret != null && MessageDigest.isEqual(
                secret.getBytes(StandardCharsets.UTF_8), properties.proxySecret().getBytes(StandardCharsets.UTF_8));
        String address = fromWebsite ? request.getHeader(ADDRESS_HEADER) : lastForwarded(request);
        return networkOf(address == null || address.isBlank() ? request.getRemoteAddr() : address.trim());
    }

    /** Cloud Run adds the real address at the end. What comes before was written by the caller. */
    private static String lastForwarded(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        return forwarded == null ? null : forwarded.substring(forwarded.lastIndexOf(',') + 1);
    }

    private static String networkOf(String address) {
        try {
            byte[] bytes = InetAddress.ofLiteral(address).getAddress();
            return HexFormat.of().formatHex(bytes.length == 4 ? bytes : Arrays.copyOf(bytes, IPV6_NETWORK_BYTES));
        } catch (IllegalArgumentException exception) {
            return "unknown";
        }
    }

    private static void refuse(HttpServletResponse response, HttpStatus status, String code) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("{\"title\":\"%s\",\"status\":%d,\"code\":\"%s\"}"
                .formatted(status.getReasonPhrase(), status.value(), code));
    }
}
