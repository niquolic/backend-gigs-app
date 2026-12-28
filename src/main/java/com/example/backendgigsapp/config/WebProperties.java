package com.example.backendgigsapp.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.List;

/**
 * Who can call the API, and how much.
 *
 * @param corsOrigins          Pages of other sites that can call it from a browser. The website does not need it:
 *                             its own server makes the calls.
 * @param proxySecret          Shared with the server of the website, which then tells the address of each visitor.
 *                             Without it, requests cannot be counted by visitor.
 * @param maxPublicRequests    Requests accepted from one address, for each route open to strangers.
 * @param publicRequestsWindow Time after which the count starts again.
 * @param maxPublicBody        Largest request accepted from a stranger.
 */
@ConfigurationProperties("web")
public record WebProperties(
        List<String> corsOrigins,
        String proxySecret,
        int maxPublicRequests,
        Duration publicRequestsWindow,
        DataSize maxPublicBody
) {
}
