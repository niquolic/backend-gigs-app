package com.example.backendgigsapp.steps;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/** The few routes of the Stripe API that the application calls, with customers and subscriptions in memory. */
public class FakeStripe {

    private static final HttpServer SERVER = start();
    private static final AtomicInteger NEXT_ID = new AtomicInteger();
    /** Subscription of each customer. NOTHING before the first payment. */
    private static final Map<String, FakeSubscription> CUSTOMERS = new ConcurrentHashMap<>();
    private static final List<Map<String, String>> CHECKOUTS = new CopyOnWriteArrayList<>();
    private static final List<String> OPEN_CHECKOUTS = new CopyOnWriteArrayList<>();
    /** Payments given back, once each. */
    private static final Set<String> REFUNDS = ConcurrentHashMap.newKeySet();
    private static final FakeSubscription NOTHING = new FakeSubscription("", "", "", 0, 0, false, Map.of());
    private static volatile boolean down;
    private static volatile boolean refusingRefunds;

    record FakeSubscription(String status, String interval, String currency, long created, long end,
                            boolean cancelled, Map<String, String> metadata) {

        String toJson(String customer) {
            return """
                    {"id":"sub_%s","object":"subscription","status":"%s","customer":"%s","currency":"%s","created":%d,
                     "cancel_at_period_end":%s,"cancel_at":null,"items":{"object":"list","data":[{"id":"si_1",
                     "object":"subscription_item","current_period_end":%d,
                     "price":{"id":"price_1","object":"price","unit_amount":%d,"recurring":{"interval":"%s"}}}]}}
                    """.formatted(customer, status, customer, currency, created, cancelled, end,
                    interval.equals("year") ? 1199 : 199, interval);
        }

        FakeSubscription with(Map<String, String> params) {
            Map<String, String> sent = new HashMap<>(metadata);
            params.forEach((name, value) -> {
                if (name.startsWith("metadata[")) {
                    sent.put(name.substring(9, name.length() - 1), value);
                }
            });
            return new FakeSubscription(status, interval, currency, created, end,
                    Boolean.parseBoolean(params.getOrDefault("cancel_at_period_end", String.valueOf(cancelled))), sent);
        }

        FakeSubscription ended() {
            return new FakeSubscription("canceled", interval, currency, created, end, cancelled, metadata);
        }
    }

    static String address() {
        return "http://localhost:" + SERVER.getAddress().getPort();
    }

    void setDown(boolean value) {
        down = value;
    }

    void subscribe(String customer, String status, String interval, String currency, Duration left, boolean cancelled) {
        Instant now = Instant.now();
        CUSTOMERS.put(customer, new FakeSubscription(status, interval, currency, now.getEpochSecond(),
                now.plus(left).getEpochSecond(), cancelled, Map.of()));
    }

    void setRefusingRefunds(boolean value) {
        refusingRefunds = value;
    }

    FakeSubscription subscriptionOf(String customer) {
        return CUSTOMERS.get(customer);
    }

    /** A renewal or a change of plan: Stripe keeps the subscription, and the date of its creation. */
    void renew(String customer, String interval, Duration left) {
        CUSTOMERS.computeIfPresent(customer, (id, sub) -> new FakeSubscription(sub.status(), interval, sub.currency(),
                sub.created(), Instant.now().plus(left).getEpochSecond(), sub.cancelled(), sub.metadata()));
    }

    void startedDaysAgo(String customer, int days) {
        CUSTOMERS.computeIfPresent(customer, (id, sub) -> new FakeSubscription(sub.status(), sub.interval(),
                sub.currency(), sub.created() - Duration.ofDays(days).toSeconds(), sub.end(), sub.cancelled(), sub.metadata()));
    }

    boolean refunded(String customer) {
        return REFUNDS.contains("pi_" + customer);
    }

    void forget(String customer) {
        CUSTOMERS.remove(customer);
    }

    boolean knows(String customer) {
        return CUSTOMERS.containsKey(customer);
    }

    Map<String, String> lastCheckout() {
        return CHECKOUTS.getLast();
    }

    List<String> openCheckouts() {
        return OPEN_CHECKOUTS;
    }

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", FakeStripe::answer);
            server.start();
            return server;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static void answer(HttpExchange exchange) throws IOException {
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String query = exchange.getRequestURI().getRawQuery();
        Map<String, String> params = readForm(body.isEmpty() ? query == null ? "" : query : body);
        String route = exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath();
        String customer = params.get("customer");

        if (down) {
            reply(exchange, 500, "{\"error\":{\"type\":\"api_error\"}}");
        } else if (route.equals("POST /v1/customers")) {
            String id = "cus_" + NEXT_ID.incrementAndGet();
            CUSTOMERS.put(id, NOTHING);
            reply(exchange, 200, "{\"id\":\"" + id + "\",\"object\":\"customer\"}");
        } else if (route.startsWith("DELETE /v1/customers/")) {
            String id = route.substring(route.lastIndexOf('/') + 1);
            if (CUSTOMERS.remove(id) == null) {
                replyMissing(exchange, "id");
            } else {
                reply(exchange, 200, "{\"id\":\"" + id + "\",\"object\":\"customer\",\"deleted\":true}");
            }
        } else if (customer != null && !CUSTOMERS.containsKey(customer)) {
            replyMissing(exchange, "customer");
        } else if (route.equals("GET /v1/subscriptions")) {
            FakeSubscription subscription = CUSTOMERS.get(customer);
            reply(exchange, 200, list(subscription == NOTHING ? "" : subscription.toJson(customer)));
        } else if (route.startsWith("GET /v1/customers/") || route.startsWith("POST /v1/customers/")) {
            String id = route.substring(route.lastIndexOf('/') + 1);
            reply(exchange, 200, "{\"id\":\"" + id + "\",\"object\":\"customer\",\"email\":\"" + id + "@test.dev\"}");
        } else if (route.startsWith("POST /v1/subscriptions/sub_")) {
            String owner = route.substring(route.indexOf("cus_"));
            reply(exchange, 200, CUSTOMERS.computeIfPresent(owner, (id, sub) -> sub.with(params)).toJson(owner));
        } else if (route.startsWith("DELETE /v1/subscriptions/sub_")) {
            String owner = route.substring(route.indexOf("cus_"));
            reply(exchange, 200, CUSTOMERS.computeIfPresent(owner, (id, sub) -> sub.ended()).toJson(owner));
        } else if (route.equals("GET /v1/invoices")) {
            String owner = params.get("subscription").substring(4);
            // The second one was paid with a credit: there is nothing to give back.
            reply(exchange, 200, list("""
                    {"id":"in_1","object":"invoice","payments":{"object":"list","data":[{"id":"inpay_1","status":"paid",
                     "amount_paid":199,"payment":{"type":"payment_intent","payment_intent":"pi_%s"}}]}},
                    {"id":"in_2","object":"invoice","payments":{"object":"list","data":[]}}""".formatted(owner)));
        } else if (route.equals("POST /v1/refunds")) {
            if (refusingRefunds) {
                reply(exchange, 500, "{\"error\":{\"type\":\"api_error\"}}");
            } else if (REFUNDS.add(params.get("payment_intent"))) {
                reply(exchange, 200, "{\"id\":\"re_1\",\"object\":\"refund\"}");
            } else {
                reply(exchange, 400, "{\"error\":{\"type\":\"invalid_request_error\",\"code\":\"charge_already_refunded\"}}");
            }
        } else if (route.equals("GET /v1/prices")) {
            reply(exchange, 200, list("{\"id\":\"price_of_" + params.get("lookup_keys[0]") + "\",\"object\":\"price\",\"unit_amount\":"
                    + (params.get("lookup_keys[0]").endsWith("yearly") ? 1199 : 199) + "}"));
        } else if (route.equals("GET /v1/checkout/sessions")) {
            reply(exchange, 200, list(OPEN_CHECKOUTS.stream().filter(id -> id.endsWith(customer))
                    .map(id -> "{\"id\":\"" + id + "\",\"object\":\"checkout.session\"}").collect(Collectors.joining(","))));
        } else if (route.endsWith("/expire")) {
            OPEN_CHECKOUTS.remove(route.split("/")[4]);
            reply(exchange, 200, "{\"object\":\"checkout.session\"}");
        } else if (route.equals("POST /v1/checkout/sessions")) {
            CHECKOUTS.add(params);
            String id = "cs_" + NEXT_ID.incrementAndGet() + "_" + customer;
            OPEN_CHECKOUTS.add(id);
            reply(exchange, 200, "{\"id\":\"" + id + "\",\"object\":\"checkout.session\",\"url\":\"https://checkout.test/" + id + "\"}");
        } else if (route.equals("GET /v1/billing_portal/configurations")) {
            reply(exchange, 200, list("{\"id\":\"bpc_other\",\"metadata\":{}},{\"id\":\"bpc_1\",\"metadata\":{\"gigs\":\"portal\"}}"));
        } else if (route.equals("POST /v1/billing_portal/sessions")) {
            reply(exchange, 200, "{\"id\":\"bps_1\",\"url\":\"https://portal.test/" + params.get("configuration") + "\"}");
        } else {
            reply(exchange, 404, "{\"error\":{\"message\":\"Unexpected route " + route + "\"}}");
        }
    }

    private static Map<String, String> readForm(String form) {
        return Arrays.stream(form.split("&")).filter(pair -> pair.contains("="))
                .map(pair -> URLDecoder.decode(pair, StandardCharsets.UTF_8).split("=", 2))
                .collect(Collectors.toMap(pair -> pair[0], pair -> pair[1]));
    }

    private static String list(String items) {
        return "{\"object\":\"list\",\"has_more\":false,\"data\":[" + items + "]}";
    }

    private static void replyMissing(HttpExchange exchange, String param) throws IOException {
        reply(exchange, 404, "{\"error\":{\"type\":\"invalid_request_error\",\"code\":\"resource_missing\",\"param\":\"" + param + "\"}}");
    }

    private static void reply(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
