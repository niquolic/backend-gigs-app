package com.example.backendgigsapp.steps;

import com.example.backendgigsapp.config.BillingProperties;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** Subscription, and what it opens. */
public class BillingSteps {

    private static final Duration MONTH = Duration.ofDays(30);

    private final GigsAppSteps app;
    private final FakeStripe stripe;
    private final JdbcClient jdbcClient;
    private final BillingProperties properties;
    private final RestClient restClient;
    private int messageStatus;

    public BillingSteps(@Value("${local.server.port}") int port, GigsAppSteps app, FakeStripe stripe,
                        JdbcClient jdbcClient, BillingProperties properties) {
        this.app = app;
        this.stripe = stripe;
        this.jdbcClient = jdbcClient;
        this.properties = properties;
        this.restClient = RestClient.create("http://localhost:" + port);
    }

    @After
    public void repairStripe() {
        stripe.setDown(false);
        stripe.setRefusingRefunds(false);
    }

    @Given("Stripe is down")
    public void stripeIsDown() {
        stripe.setDown(true);
    }

    @Given("Stripe is back")
    public void stripeIsBack() {
        stripe.setDown(false);
    }

    @Given("user {string} is subscribed")
    public void userIsSubscribed(String login) {
        userSubscribes(login, "MONTHLY", "EUR");
        userPays(login);
        userComesBack(login);
        app.responseStatusIs(200);
    }

    @When("user {string} subscribes to {string} in {string}")
    public void userSubscribes(String login, String plan, String currency) {
        app.requestMap(HttpMethod.POST, "/subscription/checkout", login, Map.of("plan", plan, "currency", currency));
    }

    @When("the payment of {string} is accepted")
    public void userPays(String login) {
        stripe.subscribe(customerOf(login), "active", "month", "eur", MONTH, false);
    }

    @When("{string} pays for a year")
    public void userPaysForYear(String login) {
        stripe.subscribe(customerOf(login), "active", "year", "eur", Duration.ofDays(45), false);
    }

    @When("the subscription of {string} becomes {string}")
    public void subscriptionBecomes(String login, String status) {
        stripe.subscribe(customerOf(login), status, "month", "eur", MONTH, false);
    }

    @When("user {string} cancels at the end of the period")
    public void userCancels(String login) {
        stripe.subscribe(customerOf(login), "active", "month", "eur", MONTH, true);
    }

    @When("user {string} cancels their subscription")
    public void userCancelsHere(String login) {
        app.requestMap(HttpMethod.POST, "/subscription/cancel", login, null);
    }

    @When("user {string} resumes their subscription")
    public void userResumes(String login) {
        app.requestMap(HttpMethod.POST, "/subscription/resume", login, null);
    }

    @When("user {string} withdraws as {string} with email {string}")
    public void userWithdraws(String login, String name, String email) {
        app.requestMap(HttpMethod.POST, "/subscription/withdraw", login, Map.of("name", name, "email", email));
    }

    @Given("{string} subscribed {int} days ago")
    public void subscribedDaysAgo(String login, int days) {
        stripe.startedDaysAgo(customerOf(login), days);
    }

    @When("the subscription of {string} renews for a {word}")
    public void subscriptionRenews(String login, String interval) {
        stripe.renew(customerOf(login), interval, MONTH);
    }

    @Given("Stripe refuses refunds: {word}")
    public void stripeRefusesRefunds(String refusing) {
        stripe.setRefusingRefunds(Boolean.parseBoolean(refusing));
    }

    @Then("the payment of {string} is refunded: {word}")
    public void paymentIsRefunded(String login, String expected) {
        assertEquals(Boolean.valueOf(expected), stripe.refunded(customerOf(login)));
    }

    @Then("Stripe keeps the withdrawal of {string} by {string}")
    public void stripeKeepsWithdrawal(String login, String name) {
        var subscription = stripe.subscriptionOf(customerOf(login));
        assertEquals("canceled", subscription.status());
        assertEquals(name, subscription.metadata().get("withdrawn_by"));
        assertNotNull(subscription.metadata().get("withdrawn_at"));
    }

    @Then("the customer {string} received the email {string}")
    public void customerReceived(String login, String subject) {
        app.mailboxReceived(customerOf(login) + "@test.dev", subject);
    }

    @Then("the last email of the customer {string} mentions {string}")
    public void lastEmailMentions(String login, String text) {
        app.lastEmailMentions(customerOf(login) + "@test.dev", text);
    }

    @Then("the customer {string} received {int} emails")
    public void customerReceivedCount(String login, int count) {
        app.mailboxCount(customerOf(login) + "@test.dev", count);
    }

    @When("the period of {string} ended {int} days ago")
    public void periodEnded(String login, int days) {
        stripe.subscribe(customerOf(login), "active", "month", "eur", Duration.ofDays(-days), false);
    }

    @When("the customer of {string} disappears from Stripe")
    public void customerDisappears(String login) {
        stripe.forget(customerOf(login));
    }

    @When("user {string} comes back from Stripe")
    public void userComesBack(String login) {
        app.requestMap(HttpMethod.POST, "/subscription/refresh", login, null);
    }

    @When("user {string} comes back from Stripe {int} times")
    public void userComesBackTimes(String login, int times) {
        for (int i = 0; i < times; i++) {
            userComesBack(login);
        }
    }

    @When("user {string} opens the portal")
    public void userOpensPortal(String login) {
        app.requestMap(HttpMethod.POST, "/subscription/portal", login, null);
    }

    @When("Stripe sends {string} about {string}")
    public void stripeSends(String type, String login) {
        sendMessage(type, customerOf(login), properties.webhookSecret());
    }

    @When("a stranger sends {string} about {string}")
    public void strangerSends(String type, String login) {
        sendMessage(type, customerOf(login), "another-secret");
    }

    @When("Stripe sends {string} about an unknown customer")
    public void stripeSendsUnknown(String type) {
        sendMessage(type, "cus_unknown", properties.webhookSecret());
    }

    @Then("the message is answered with {int}")
    public void messageIsAnsweredWith(int status) {
        assertEquals(status, messageStatus);
    }

    @Then("the payment page asks for {string} in {string}")
    public void paymentPageAsksFor(String priceName, String currency) {
        app.responseStatusIs(200);
        assertTrue(String.valueOf(app.requireMapBody().get("url")).startsWith("https://checkout.test/"));
        Map<String, String> sent = stripe.lastCheckout();
        assertEquals("subscription", sent.get("mode"));
        assertEquals("price_of_" + priceName, sent.get("line_items[0][price]"));
        assertEquals(currency, sent.get("currency"));
        assertEquals("false", sent.get("managed_payments[enabled]"));
        assertTrue(sent.get("custom_text[submit][message]").contains("http://web.test/legal/terms"));
        assertEquals("http://web.test/dashboard/subscription?from=checkout", sent.get("success_url"));
    }

    @Then("only {int} payment page is open for {string}")
    public void openPages(int count, String login) {
        String customer = customerOf(login);
        assertEquals(count, stripe.openCheckouts().stream().filter(id -> id.endsWith("_" + customer)).count());
    }

    @Then("user {string} has access: {word}")
    public void userHasAccess(String login, String access) {
        app.requestMap(HttpMethod.GET, "/subscription", login, null);
        app.responseStatusIs(200);
        assertEquals(Boolean.valueOf(access), app.requireMapBody().get("premium"));
        app.requestMap(HttpMethod.GET, "/insights", login, null);
        app.responseStatusIs(Boolean.parseBoolean(access) ? 200 : 403);
    }

    @Then("the subscription of {string} has an end: {word}")
    public void subscriptionHasEnd(String login, String expected) {
        app.requestMap(HttpMethod.GET, "/subscription", login, null);
        Map<?, ?> current = (Map<?, ?>) app.requireMapBody().get("current");
        assertEquals("MONTHLY", current.get("plan"));
        assertEquals("EUR", current.get("currency"));
        assertEquals(Boolean.valueOf(expected), current.get("endsAt") != null);
    }

    @Then("Stripe knows the customer {string}: {word}")
    public void stripeKnows(String customer, String expected) {
        assertEquals(Boolean.valueOf(expected), stripe.knows(customer));
    }

    @Then("deleting {string} ends their subscription")
    public void deletingEndsSubscription(String login) {
        String customer = customerOf(login);
        app.requestMap(HttpMethod.POST, "/user/delete", login, Map.of("password", "correct-horse-123"));
        app.responseStatusIs(204);
        assertFalse(stripe.knows(customer));
    }

    @Then("the insights count {string} by month and {string} by weekday")
    public void insightsCount(String months, String weekdays) {
        assertEquals(months, join("months"));
        assertEquals(weekdays, join("weekdays"));
    }

    @Then("the {string} are {string}")
    public void insightIs(String name, String expected) {
        assertEquals(expected, ((List<?>) app.requireMapBody().get(name)).stream()
                .map(item -> ((Map<?, ?>) item).values().stream().map(String::valueOf).collect(Collectors.joining("/")))
                .collect(Collectors.joining(", ")));
    }

    @Then("{string} is {string}")
    public void valueIs(String path, String expected) {
        Object value = app.requireMapBody();
        for (String name : path.split("\\.")) {
            value = value == null ? null : ((Map<?, ?>) value).get(name);
        }
        assertEquals(expected, String.valueOf(value));
    }

    private String join(String name) {
        return ((List<?>) app.requireMapBody().get(name)).stream().map(String::valueOf).collect(Collectors.joining(" "));
    }

    private String customerOf(String login) {
        return jdbcClient.sql("select customer_id from subscriptions s join users u on u.id = s.user_id where u.login = :login")
                .param("login", login).query(String.class).single();
    }

    private void sendMessage(String type, String customer, String secret) {
        // Another version of the API than ours: only the customer is read.
        String payload = """
                {"id":"evt_1","object":"event","api_version":"2025-03-31.basil","type":"%s",
                 "data":{"object":{"id":"sub_1","object":"subscription","customer":"%s","status":"active"}}}
                """.formatted(type, customer);
        long time = Instant.now().getEpochSecond();
        messageStatus = restClient.post().uri("/stripe/webhook")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Stripe-Signature", "t=" + time + ",v1=" + sign(time + "." + payload, secret))
                .body(payload)
                .exchange((request, response) -> response.getStatusCode().value());
    }

    private static String sign(String text, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
