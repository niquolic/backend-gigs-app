package com.example.backendgigsapp.billing;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The command must finish whatever a former run left in the account. */
class StripeSetupTest {

    private record Portal(String id, boolean isDefault, boolean ours) {
    }

    private final List<Portal> active = new ArrayList<>();
    private final List<String> settings = new ArrayList<>();
    private final List<String> renames = new ArrayList<>();
    private String productName = "Showmory Premium";
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", this::answer);
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void createsOnePortalThenKeepsIt() throws Exception {
        run();
        run();
        assertEquals(List.of("bpc_1"), ids());
    }

    @Test
    void repairsARunThatStoppedOnTheDefaultPortal() throws Exception {
        active.add(new Portal("bpc_new", false, true));
        active.add(new Portal("bpc_default", true, true));
        run();
        assertEquals(List.of("bpc_default"), ids());
        assertTrue(settings.getLast().contains("bpc_default") && settings.getLast()
                .contains("features[subscription_cancel][enabled]=false"), settings.getLast());
    }

    @Test
    void leavesThePortalsOfOthersAlone() throws Exception {
        active.add(new Portal("bpc_other", true, false));
        run();
        assertEquals(List.of("bpc_other", "bpc_2"), ids());
    }

    @Test
    void renamesTheProductOfAFormerRunOnce() throws Exception {
        productName = "Former name";
        run();
        run();
        assertEquals(List.of("name=Showmory Premium"), renames);
    }

    private void run() throws Exception {
        new StripeSetup(StripeGateway.newClient("test-only-stripe-key",
                "http://localhost:" + server.getAddress().getPort())).run();
    }

    private List<String> ids() {
        return active.stream().map(Portal::id).toList();
    }

    private void answer(HttpExchange exchange) throws IOException {
        String body = URLDecoder.decode(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8),
                StandardCharsets.UTF_8);
        String path = exchange.getRequestURI().getPath();
        boolean post = exchange.getRequestMethod().equals("POST");
        String id = path.substring(path.lastIndexOf('/') + 1);
        if (path.equals("/v1/billing_portal/configurations") && post) {
            Portal created = new Portal("bpc_" + (active.size() + 1), active.isEmpty(), true);
            active.add(created);
            reply(exchange, 200, json(created));
        } else if (path.equals("/v1/billing_portal/configurations")) {
            reply(exchange, 200, list(active.stream().map(StripeSetupTest::json).collect(Collectors.joining(","))));
        } else if (path.startsWith("/v1/billing_portal/configurations/")) {
            Portal portal = active.stream().filter(item -> item.id().equals(id)).findFirst().orElseThrow();
            if (!body.contains("active=false")) {
                settings.add(id + " " + body);
                reply(exchange, 200, json(portal));
            } else if (portal.isDefault()) {
                reply(exchange, 400, "{\"error\":{\"type\":\"invalid_request_error\",\"message\":\"default\"}}");
            } else {
                active.remove(portal);
                reply(exchange, 200, json(portal));
            }
        } else if (path.equals("/v1/prices") && !post) {
            reply(exchange, 200, list(""));
        } else if (path.equals("/v1/products/gigs_premium")) {
            if (post) {
                renames.add(body);
                productName = body.substring("name=".length());
            }
            reply(exchange, 200, "{\"id\":\"gigs_premium\",\"name\":\"%s\"}".formatted(productName));
        } else {
            reply(exchange, 200, "{\"id\":\"any\"}");
        }
    }

    private static String json(Portal portal) {
        return "{\"id\":\"%s\",\"is_default\":%s,\"metadata\":{%s}}"
                .formatted(portal.id(), portal.isDefault(), portal.ours() ? "\"gigs\":\"portal\"" : "");
    }

    private static String list(String items) {
        return "{\"object\":\"list\",\"data\":[" + items + "]}";
    }

    private static void reply(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
