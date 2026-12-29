package com.example.backendgigsapp.steps;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

public class GigsAppSteps {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final JdbcClient jdbcClient;
    private final Map<String, String> tokens = new ConcurrentHashMap<>();
    private final Map<String, String> devices = new ConcurrentHashMap<>();
    private final Map<String, String> gigIds = new ConcurrentHashMap<>();
    private final Map<String, String> ownerIds = new ConcurrentHashMap<>();

    private ResponseEntity<String> lastResponse;

    private final RecordingEmailSender mailbox;
    private String emailToken;

    public GigsAppSteps(@Value("${local.server.port}") int port, ObjectMapper objectMapper, JdbcClient jdbcClient,
                        RecordingEmailSender mailbox) {
        this.mailbox = mailbox;
        this.jdbcClient = jdbcClient;
        this.restClient = RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .build();
        this.objectMapper = objectMapper;
    }

    @Given("user {string} is registered with password {string}")
    public void userIsRegistered(String login, String password) {
        register(login, password, null, null);
        assertEquals(201, lastResponse.getStatusCode().value(), responseBody());
    }

    @When("user {string} registers with password {string}")
    public void userRegisters(String login, String password) {
        register(login, password, null, null);
    }

    @When("user {string} registers with password {string}, language {string} and currency {string}")
    public void userRegistersWithPreferences(String login, String password, String language, String currency) {
        register(login, password, language, currency);
    }

    @When("user {string} logs in with password {string}")
    public void userLogsIn(String login, String password) {
        requestText(HttpMethod.POST, "/login", null, Map.of("login", login, "password", password));
        if (lastResponse.getStatusCode().is2xxSuccessful() && lastResponse.getBody() != null) {
            tokens.put(login, lastResponse.getBody());
            String device = lastResponse.getHeaders().getFirst("X-Device-Token");
            if (device != null) {
                devices.put(login, device);
            }
        }
    }

    @When("user {string} logs in from their known browser with password {string}")
    public void userLogsInFromKnownBrowser(String login, String password) {
        userLogsInFromBrowserOf(login, login, password);
    }

    @When("user {string} logs in from the browser of {string} with password {string}")
    public void userLogsInFromBrowserOf(String login, String owner, String password) {
        lastResponse = restClient.post().uri("/login")
                .headers(headers -> headers.addAll(jsonHeaders(null)))
                .header("X-Device-Token", devices.get(owner))
                .body(Map.of("login", login, "password", password))
                .exchange((request, response) -> ResponseEntity.status(response.getStatusCode()).body(
                        new String(response.getBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
    }

    @When("user {string} fails to log in {int} times from their known browser")
    public void userFailsFromKnownBrowser(String login, int times) {
        for (int i = 0; i < times; i++) {
            userLogsInFromKnownBrowser(login, "incorrect-password");
            responseStatusIs(404);
        }
    }

    @When("the browser token of {string} is used as a session")
    public void browserTokenIsUsedAsSession(String login) {
        tokens.put(login, devices.get(login));
        requestText(HttpMethod.GET, "/user/account", login, null);
    }

    @When("user {string} sets their profile to {string}")
    public void userSetsProfile(String login, String choices) {
        List<String> chosen = List.of(choices.split(","));
        requestMap(HttpMethod.PUT, "/user/profile", login, Map.of(
                "isPublic", chosen.contains("public"),
                "showReviews", chosen.contains("reviews"),
                "showUpcoming", chosen.contains("upcoming")));
    }

    @When("user {string} shows their support in a public profile: {word}")
    public void userShowsSupport(String login, String shown) {
        requestMap(HttpMethod.PUT, "/user/profile", login, Map.of(
                "isPublic", true, "showReviews", false, "showUpcoming", false,
                "showSupport", Boolean.valueOf(shown)));
    }

    @When("user {string} changes their login to {string} with password {string}")
    public void userChangesLogin(String login, String newLogin, String password) {
        requestMap(HttpMethod.PUT, "/user/login", login, Map.of("login", newLogin, "password", password));
    }

    @Given("the login of {string} was {string} before the rules")
    public void loginIsOlderThanRules(String login, String formerLogin) {
        jdbcClient.sql("update users set login = :former where login = :login")
                .param("former", formerLogin).param("login", login).update();
    }

    /** For a Background: the users of the former scenarios are still there. */
    @Given("member {string} is logged in")
    public void memberIsLoggedIn(String login) {
        if (jdbcClient.sql("select count(*) from users where login = :login").param("login", login)
                .query(Integer.class).single() == 0) {
            userIsRegistered(login, "correct-horse-123");
        }
        userLogsIn(login, "correct-horse-123");
    }

    @When("user {string} opens the profile of {string}")
    public void userOpensProfile(String reader, String login) {
        requestMap(HttpMethod.GET, "/profiles?login=" + login, reader, null);
    }

    @When("user {string} asks for page {int} of the gigs of {string}")
    public void userAsksForGigs(String reader, int page, String login) {
        requestMap(HttpMethod.GET, "/profiles/gigs?login=" + login + "&page=" + page, reader, null);
    }

    @When("a stranger opens the profile of {string}")
    public void strangerOpensProfile(String login) {
        requestMap(HttpMethod.GET, "/profiles?login=" + login, null, null);
    }

    @When("a stranger asks for page {int} of the gigs of {string}")
    public void strangerAsksForGigs(int page, String login) {
        requestMap(HttpMethod.GET, "/profiles/gigs?login=" + login + "&page=" + page, null, null);
    }

    @Then("the profile shows {int} past gigs and {int} upcoming gigs")
    public void profileShows(int past, int upcoming) {
        Map<?, ?> body = requireMapBody();
        assertEquals(past, body.get("totalGigs"));
        assertEquals(past, ((List<?>) ((Map<?, ?>) body.get("gigs")).get("content")).size());
        assertEquals(upcoming, ((List<?>) body.get("upcoming")).size());
    }

    /** Field names are looked for with their quotes, so that "id" does not match a longer word. */
    @Then("the profile never mentions {string}")
    public void profileNeverMentions(String words) {
        for (String word : words.split(",")) {
            String wanted = word.contains(" ") ? word : "\"" + word + "\"";
            assertFalse(responseBody().contains(wanted), word + " in " + responseBody());
        }
    }

    @Then("the answer mentions {string}")
    public void answerMentions(String text) {
        assertTrue(responseBody().contains(text), text + " in " + responseBody());
    }

    @Then("the first public gig has the review {string}")
    public void firstPublicGigHasReview(String review) {
        List<?> gigs = (List<?>) ((Map<?, ?>) requireMapBody().get("gigs")).get("content");
        assertEquals(review, ((Map<?, ?>) gigs.getFirst()).get("review"));
    }

    @Then("the page has {int} gigs and more to come: {word}")
    public void publicPageIs(int count, String hasNext) {
        assertEquals(count, ((List<?>) requireMapBody().get("content")).size());
        assertEquals(Boolean.valueOf(hasNext), requireMapBody().get("hasNext"));
    }

    @When("user {string} looks for members named {string}")
    public void userSearchesMembers(String login, String text) {
        requestText(HttpMethod.GET, "/members?q=" + text, login, null);
    }

    @When("user {string} follows {string}")
    public void userFollows(String login, String followed) {
        requestText(HttpMethod.PUT, "/follows?login=" + followed, login, null);
    }

    @When("user {string} stops following {string}")
    public void userUnfollows(String login, String followed) {
        requestText(HttpMethod.DELETE, "/follows?login=" + followed, login, null);
    }

    @When("a stranger asks for {string}")
    public void strangerAsksFor(String path) {
        requestText(HttpMethod.GET, path, null, null);
    }

    @When("user {string} opens their follows")
    public void userOpensFollows(String login) {
        requestMap(HttpMethod.GET, "/follows", login, null);
    }

    @When("user {string} opens page {int} of their feed")
    public void userOpensFeed(String login, int page) {
        requestMap(HttpMethod.GET, "/feed?page=" + page, login, null);
    }

    @When("user {string} opens the upcoming gigs of their feed")
    public void userOpensUpcomingFeed(String login) {
        requestText(HttpMethod.GET, "/feed/upcoming", login, null);
    }

    @When("user {string} was at {string} in {string}, {int} days from now, for {string}, rated {string}")
    public void userWasAt(String login, String venue, String city, int days, String bands, String rating) {
        Map<String, Object> body = gigPayload(null, venue);
        body.put("city", city);
        body.put("date", dayFromNow(days));
        body.put("bands", List.of(bands.split(", ")));
        body.put("rating", rating.isEmpty() ? null : Double.valueOf(rating));
        body.put("review", "Review of " + login);
        requestMap(HttpMethod.POST, "/addGigToList", login, body);
        assertTrue(lastResponse.getStatusCode().is2xxSuccessful(), responseBody());
    }

    @When("user {string} opens the concert at {string} in {string}, {int} days from now")
    public void userOpensConcert(String login, String venue, String city, int days) {
        requestMap(HttpMethod.GET, "/concerts?date=" + dayFromNow(days) + "&venue=" + venue + "&city=" + city, login, null);
    }

    @When("user {string} opens the artist {string}")
    public void userOpensArtist(String login, String name) {
        requestMap(HttpMethod.GET, "/artists?name=" + name, login, null);
    }

    @When("user {string} opens page {int} of the concerts of the artist {string}")
    public void userOpensArtistConcerts(String login, int page, String name) {
        requestMap(HttpMethod.GET, "/artists/concerts?page=" + page + "&name=" + name, login, null);
    }

    @When("user {string} opens the venue {string} in {string}")
    public void userOpensVenue(String login, String name, String city) {
        requestMap(HttpMethod.GET, "/venues?name=" + name + "&city=" + city, login, null);
    }

    @When("user {string} opens {string}")
    public void userOpensPath(String login, String path) {
        requestMap(HttpMethod.GET, path, login, null);
    }

    @Then("the members who were there are {string}")
    public void attendeesAre(String logins) {
        assertEquals(logins, logins((List<?>) requireMapBody().get("attendees")));
    }

    @Then("the concert has {string}, {int} members and an average of {string}")
    public void concertIs(String bands, int members, String average) {
        Map<?, ?> summary = (Map<?, ?>) requireMapBody().get("summary");
        assertEquals(bands, String.join(", ", ((List<?>) summary.get("bands")).stream().map(String::valueOf).toList()));
        assertEquals(members, summary.get("members"));
        assertEquals(average.isEmpty() ? null : Double.valueOf(average), summary.get("averageRating"));
    }

    @Then("the concert has nothing to show")
    public void concertIsEmpty() {
        assertNull(requireMapBody().get("summary"));
        assertEquals(List.of(), requireMapBody().get("attendees"));
    }

    @Then("the page of {string} has {int} members, {int} concerts and an average of {string}")
    public void communityPageIs(String name, int members, int concerts, String average) {
        Map<?, ?> stats = (Map<?, ?>) requireMapBody().get("stats");
        assertEquals(name, requireMapBody().get("name"));
        assertEquals(members, stats.get("members"));
        assertEquals(concerts, stats.get("concerts"));
        assertEquals(average.isEmpty() ? null : Double.valueOf(average), stats.get("averageRating"));
        assertEquals(Math.min(concerts, 10),
                ((List<?>) ((Map<?, ?>) requireMapBody().get("concerts")).get("content")).size());
    }

    @Then("the top artist is {string} with {int} concerts")
    public void topArtistIs(String band, int count) {
        Map<?, ?> top = (Map<?, ?>) ((List<?>) requireMapBody().get("topBands")).getFirst();
        assertEquals(band, top.get("band"));
        assertEquals(count, top.get("count"));
    }

    private static String dayFromNow(int days) {
        return LocalDate.now(ZoneId.of("Europe/Paris")).plusDays(days).toString();
    }

    @Then("the members are {string}")
    public void membersAre(String logins) {
        assertEquals(logins, logins(objectMapper.readValue(responseBody(), List.class)));
    }

    @Then("the upcoming feed comes from {string}")
    public void upcomingFeedComesFrom(String logins) {
        assertEquals(logins, logins(objectMapper.readValue(responseBody(), List.class)));
    }

    @Then("the feed comes from {string}")
    public void feedComesFrom(String logins) {
        assertEquals(logins, logins((List<?>) requireMapBody().get("content")));
    }

    @Then("they follow {string} and are followed by {string} among {int}")
    public void followsAre(String following, String followers, int count) {
        assertEquals(following, logins((List<?>) requireMapBody().get("following")));
        assertEquals(followers, logins((List<?>) requireMapBody().get("followers")));
        assertEquals(count, requireMapBody().get("followerCount"));
    }

    @Then("the first gig of the feed is rated {string} with review {string}")
    public void firstFeedGigIs(String rating, String review) {
        Map<?, ?> gig = (Map<?, ?>) ((List<?>) requireMapBody().get("content")).getFirst();
        assertEquals(Double.valueOf(rating), gig.get("rating"));
        assertEquals(review.isEmpty() ? null : review, gig.get("review"));
        assertEquals("Le Splendid", gig.get("venue"));
        assertFalse(((List<?>) gig.get("bands")).isEmpty());
    }

    @Then("the profile is followed: {word}, by {int}")
    public void profileIsFollowed(String followed, int followers) {
        assertEquals(Boolean.valueOf(followed), requireMapBody().get("followed"));
        assertEquals(followers, requireMapBody().get("followers"));
    }

    private static String logins(List<?> items) {
        return items.stream().map(item -> String.valueOf(((Map<?, ?>) item).get("login")))
                .collect(Collectors.joining(", "));
    }

    @Then("response status is {int}")
    public void responseStatusIs(int expectedStatus) {
        assertNotNull(lastResponse, "No HTTP response has been captured");
        assertEquals(expectedStatus, lastResponse.getStatusCode().value(), responseBody());
    }

    @Then("response contains a JWT")
    public void responseContainsJwt() {
        assertNotNull(lastResponse);
        assertNotNull(lastResponse.getBody());
        assertTrue(lastResponse.getBody().matches(
                "[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+"
        ), "The login response should be a signed JWT");
    }

    @When("an unauthenticated client requests preferences")
    public void unauthenticatedClientRequestsPreferences() {
        requestText(HttpMethod.GET, "/user/preferences", null, null);
    }

    @When("an unauthenticated client updates preferences")
    public void unauthenticatedClientUpdatesPreferences() {
        requestText(HttpMethod.PUT, "/user/preferences", null,
                Map.of("language", "fr", "currency", "EUR"));
    }

    @When("user {string} requests their preferences")
    public void userRequestsPreferences(String login) {
        requestMap(HttpMethod.GET, "/user/preferences", login, null);
    }

    @When("user {string} updates preferences to language {string} and currency {string}")
    public void userUpdatesPreferences(String login, String language, String currency) {
        requestMap(HttpMethod.PUT, "/user/preferences", login,
                Map.of("language", language, "currency", currency));
    }

    @When("user {string} updates preferences to language {string}, currency {string} and theme {string}")
    public void userUpdatesPreferencesWithTheme(String login, String language, String currency, String theme) {
        requestMap(HttpMethod.PUT, "/user/preferences", login,
                Map.of("language", language, "currency", currency, "theme", theme));
    }

    @Then("response contains venue {string}")
    public void responseContainsVenue(String venue) {
        assertEquals(venue, requireMapBody().get("venue"));
    }

    @Then("response preferences are language {string} and currency {string}")
    public void responsePreferencesAre(String language, String currency) {
        Map body = requireMapBody();
        assertEquals(language, body.get("language"));
        assertEquals(currency, body.get("currency"));
    }

    @Then("the response theme is {string}")
    public void responseThemeIs(String theme) {
        assertEquals(theme, requireMapBody().get("theme"));
    }

    @When("user {string} creates a gig")
    public void userCreatesGig(String login) {
        requestMap(HttpMethod.POST, "/addGigToList", login, gigPayload(null, "Le Splendid"));
        Map response = requireMapBody();
        gigIds.put(login, String.valueOf(response.get("id")));
        ownerIds.put(login, String.valueOf(response.get("userId")));
    }

    @When("user {string} reads their gig")
    public void userReadsTheirGig(String login) {
        requestMap(HttpMethod.GET, "/getGigById?id=" + gigId(login), login, null);
    }

    @When("user {string} updates their gig venue to {string}")
    public void userUpdatesTheirGig(String login, String venue) {
        requestMap(HttpMethod.POST, "/editGig", login, gigPayload(gigId(login), venue));
    }

    @When("user {string} deletes their gig")
    public void userDeletesTheirGig(String login) {
        requestText(HttpMethod.DELETE, "/deleteGig?id=" + gigId(login), login, null);
    }

    @When("user {string} tries to update {string}'s gig to venue {string}")
    public void userTriesToUpdateAnotherUsersGig(String login, String owner, String venue) {
        requestMap(HttpMethod.POST, "/editGig", login, gigPayload(gigId(owner), venue));
    }

    @When("user {string} tries to read {string}'s gig")
    public void userTriesToReadAnotherUsersGig(String login, String owner) {
        requestMap(HttpMethod.GET, "/getGigById?id=" + gigId(owner), login, null);
    }

    @When("user {string} tries to delete {string}'s gig")
    public void userTriesToDeleteAnotherUsersGig(String login, String owner) {
        requestText(HttpMethod.DELETE, "/deleteGig?id=" + gigId(owner), login, null);
    }

    @Then("the gig created by {string} still has venue {string}")
    public void gigStillHasVenue(String owner, String venue) {
        requestMap(HttpMethod.GET, "/getGigById?id=" + gigId(owner), owner, null);
        assertEquals(200, lastResponse.getStatusCode().value(), responseBody());
        assertEquals(venue, requireMapBody().get("venue"));
    }

    @Then("the gig created by {string} still belongs to that user")
    public void gigStillBelongsToOwner(String owner) {
        requestMap(HttpMethod.GET, "/getGigById?id=" + gigId(owner), owner, null);
        assertEquals(200, lastResponse.getStatusCode().value(), responseBody());
        assertEquals(ownerIds.get(owner), requireMapBody().get("userId"));
    }

    @Then("the gig created by {string} no longer exists")
    public void gigNoLongerExists(String owner) {
        requestMap(HttpMethod.GET, "/getGigById?id=" + gigId(owner), owner, null);
        assertEquals(404, lastResponse.getStatusCode().value(), responseBody());
    }

    @Then("no data remains for the gig created by {string}")
    public void noDataRemainsForGig(String owner) {
        assertEquals(0, jdbcClient.sql("""
                        select (select count(*) from gigs where id = :id)
                             + (select count(*) from gig_artists where gig_id = :id)
                        """)
                .param("id", UUID.fromString(gigId(owner)))
                .query(Integer.class).single());
    }

    @Then("response bands are {string}")
    public void responseBandsAre(String bands) {
        assertEquals(List.of(bands.split(", ")), requireMapBody().get("bands"));
    }

    @When("user {string} updates their gig bands to {string}")
    public void userUpdatesTheirGigBands(String login, String bands) {
        Map<String, Object> body = gigPayload(gigId(login), "Le Splendid");
        body.put("bands", List.of(bands.split(", ")));
        requestMap(HttpMethod.POST, "/editGig", login, body);
    }

    @When("user {string} reads the gig with id {string}")
    public void userReadsGigWithId(String login, String id) {
        requestMap(HttpMethod.GET, "/getGigById?id=" + id, login, null);
    }

    @Then("gig stats are {int} gigs for a total price of {double}")
    public void gigStatsAre(int gigs, double price) {
        Map<?, ?> body = requireMapBody();
        assertEquals(gigs, body.get("totalNumberOfGigs"));
        assertEquals(price, ((Number) body.get("totalPrice")).doubleValue());
    }

    @When("user {string} saves a gig {int} days from now rated {string} with review {string}")
    public void userSavesRatedGig(String login, int days, String rating, String review) {
        Map<String, Object> body = gigPayload(null, "Le Splendid");
        body.put("date", dayFromNow(days));
        body.put("rating", rating.isEmpty() ? null : Double.valueOf(rating));
        body.put("review", review);
        requestMap(HttpMethod.POST, "/addGigToList", login, body);
        if (lastResponse.getStatusCode().is2xxSuccessful()) {
            gigIds.put(login, String.valueOf(requireMapBody().get("id")));
        }
    }

    @When("user {string} saves a review of {int} characters")
    public void userSavesLongReview(String login, int length) {
        userSavesRatedGig(login, -1, "", "a".repeat(length));
    }

    @Then("response rating is {string} and review is {string}")
    public void responseRatingAndReviewAre(String rating, String review) {
        assertEquals(rating.isEmpty() ? null : Double.valueOf(rating), requireMapBody().get("rating"));
        assertEquals(review.isEmpty() ? null : review, requireMapBody().get("review"));
    }

    @Then("rating stats of {string} are {string} with average {double}")
    public void ratingStatsAre(String login, String expected, double average) {
        requestMap(HttpMethod.GET, "/getRatingStatsOfUser", login, null);
        Map<?, ?> body = requireMapBody();
        assertEquals(expected, ((List<?>) body.get("distribution")).stream()
                .map(item -> (Map<?, ?>) item)
                .map(item -> item.get("rating") + "=" + item.get("count"))
                .collect(java.util.stream.Collectors.joining(", ")));
        assertEquals(average, ((Number) body.get("average")).doubleValue(), 0.001);
    }

    @Then("user {string} has {int} gigs in total and {int} in every ranking")
    public void userHasGigsInRankings(String login, int listed, int counted) throws Exception {
        requestText(HttpMethod.GET, "/getGigsByUserId", login, null);
        assertEquals(listed, objectMapper.readValue(lastResponse.getBody(), List.class).size());
        requestMap(HttpMethod.GET, "/getGigStats", login, null);
        assertEquals(counted, requireMapBody().get("totalNumberOfGigs"));
        for (String path : List.of("/getStatsOfUser", "/getCountryRankingOfUser", "/getVenueStatsOfUser", "/getYearStatsOfUser")) {
            requestMap(HttpMethod.GET, path, login, null);
            assertEquals(counted, sumOfCounts((List<?>) requireMapBody().get("content")), path);
        }
        for (String path : List.of("/getCountryStatsOfUser", "/getGigsPerYearOfUser")) {
            requestText(HttpMethod.GET, path, login, null);
            assertEquals(counted, sumOfCounts(objectMapper.readValue(lastResponse.getBody(), List.class)), path);
        }
    }

    private int sumOfCounts(List<?> stats) {
        return stats.stream().mapToInt(item -> ((Number) ((Map<?, ?>) item).get("count")).intValue()).sum();
    }

    @When("an unauthenticated client requests the gigs list")
    public void unauthenticatedClientRequestsGigs() {
        requestText(HttpMethod.GET, "/getGigsByUserId", null, null);
    }

    @When("user {string} requests the gigs list")
    public void userRequestsGigs(String login) {
        requestText(HttpMethod.GET, "/getGigsByUserId", login, null);
    }

    @When("user {string} has {int} gigs at venue {string} in {string}")
    public void userHasGigsAtVenue(String login, int count, String venue, String city) {
        for (int i = 0; i < count; i++) {
            Map<String, Object> body = gigPayload(null, venue);
            body.put("city", city);
            requestMap(HttpMethod.POST, "/addGigToList", login, body);
            assertEquals(201, lastResponse.getStatusCode().value(), responseBody());
        }
    }

    @When("user {string} requests page {int} of their venue stats")
    public void userRequestsVenueStats(String login, int page) {
        requestMap(HttpMethod.GET, "/getVenueStatsOfUser?page=" + page, login, null);
    }

    @When("user {string} has one gig in each of {string}")
    public void userHasOneGigInEachCountry(String login, String countries) {
        for (String country : countries.split(", ")) {
            Map<String, Object> body = gigPayload(null, "Arena");
            body.put("country", country);
            requestMap(HttpMethod.POST, "/addGigToList", login, body);
            assertEquals(201, lastResponse.getStatusCode().value(), responseBody());
        }
    }

    @Then("page {int} of the country ranking of {string} is {string} with next page {word}")
    public void countryRankingIs(int page, String login, String expected, String hasNext) {
        requestMap(HttpMethod.GET, "/getCountryRankingOfUser?page=" + page, login, null);
        Map<?, ?> body = requireMapBody();
        String actual = ((List<?>) body.get("content")).stream()
                .map(item -> (Map<?, ?>) item)
                .map(item -> item.get("country") + "=" + item.get("count"))
                .collect(java.util.stream.Collectors.joining(", "));
        assertEquals(expected, actual);
        assertEquals(Boolean.valueOf(hasNext), body.get("hasNext"));
    }

    @When("an unauthenticated client requests venue stats")
    public void unauthenticatedClientRequestsVenueStats() {
        requestText(HttpMethod.GET, "/getVenueStatsOfUser", null, null);
    }

    @Then("venue stats are {string} with next page {word}")
    public void venueStatsAre(String expected, String hasNext) {
        Map<?, ?> body = requireMapBody();
        String actual = ((List<?>) body.get("content")).stream()
                .map(item -> (Map<?, ?>) item)
                .map(item -> item.get("venue") + "/" + item.get("city") + "=" + item.get("count"))
                .collect(java.util.stream.Collectors.joining(", "));
        assertEquals(expected, actual);
        assertEquals(Boolean.valueOf(hasNext), body.get("hasNext"));
    }

    @When("user {string} has {int} gigs on {string} with bands {string}")
    public void userHasGigsOnDate(String login, int count, String date, String bands) {
        for (int i = 0; i < count; i++) {
            Map<String, Object> body = gigPayload(null, "Zenith");
            body.put("date", date);
            body.put("bands", List.of(bands.split(", ")));
            requestMap(HttpMethod.POST, "/addGigToList", login, body);
            assertEquals(201, lastResponse.getStatusCode().value(), responseBody());
        }
    }

    @When("user {string} requests page {int} of their year stats")
    public void userRequestsYearStats(String login, int page) {
        requestMap(HttpMethod.GET, "/getYearStatsOfUser?page=" + page, login, null);
    }

    @When("an unauthenticated client requests year stats")
    public void unauthenticatedClientRequestsYearStats() {
        requestText(HttpMethod.GET, "/getYearStatsOfUser", null, null);
    }

    @Then("year stats are {string} with next page {word}")
    public void yearStatsAre(String expected, String hasNext) {
        Map<?, ?> body = requireMapBody();
        String actual = ((List<?>) body.get("content")).stream()
                .map(item -> (Map<?, ?>) item)
                .map(item -> item.get("year") + "=" + item.get("count"))
                .collect(java.util.stream.Collectors.joining(", "));
        assertEquals(expected, actual);
        assertEquals(Boolean.valueOf(hasNext), body.get("hasNext"));
    }

    @Then("user {string} has seen {int} different bands")
    public void userHasSeenDifferentBands(String login, int bands) {
        requestMap(HttpMethod.GET, "/getGigStats", login, null);
        assertEquals(200, lastResponse.getStatusCode().value(), responseBody());
        Map<?, ?> body = requireMapBody();
        assertEquals(bands, body.get("totalNumberOfBands"));
    }

    @When("user {string} logs out")
    public void userLogsOut(String login) {
        requestText(HttpMethod.POST, "/logout", login, null);
    }

    @When("user {string} registers with password {string}, email {string} and language {string}")
    public void userRegistersWithEmail(String login, String password, String email, String language) {
        requestText(HttpMethod.POST, "/register", null,
                Map.of("login", login, "password", password, "email", email, "language", language));
    }

    @Given("user {string} has the confirmed email {string}")
    public void userHasConfirmedEmail(String login, String email) {
        userRegistersWithEmail(login, "correct-horse-123", email, "fr");
        responseStatusIs(201);
        mailboxReceived(email, "Confirmez votre adresse email");
        linkIsUsedToConfirm();
        responseStatusIs(204);
        userLogsIn(login, "correct-horse-123");
        responseStatusIs(200);
    }

    @Then("{string} received the email {string}")
    public void mailboxReceived(String address, String subject) {
        var message = mailbox.last(address);
        assertNotNull(message, "No email for " + address);
        assertEquals(subject, message.subject());
        var link = java.util.regex.Pattern.compile("http://web\\.test/\\S+#(\\S+)").matcher(message.text());
        if (link.find()) {
            emailToken = link.group(1);
            assertTrue(message.html().contains(link.group()), "Both versions of the email need the link");
        }
    }

    void lastEmailMentions(String address, String text) {
        assertTrue(mailbox.last(address).text().contains(text), text + " in " + mailbox.last(address).text());
    }

    @Then("{string} received {int} emails")
    public void mailboxCount(String address, int count) {
        assertEquals(count, mailbox.count(address));
    }

    @When("the link is used to confirm the email")
    public void linkIsUsedToConfirm() {
        requestText(HttpMethod.POST, "/email/confirm", null, Map.of("token", emailToken));
    }

    @When("the link is used to choose the password {string}")
    public void linkIsUsedToReset(String password) {
        requestText(HttpMethod.POST, "/password/reset", null, Map.of("token", emailToken, "password", password));
    }

    @When("the link expires")
    public void linkExpires() {
        jdbcClient.sql("update account_tokens set expires_at = now() - interval '1 second'").update();
    }

    @When("someone forgot the password of {string}")
    public void someoneForgotPassword(String email) {
        requestText(HttpMethod.POST, "/password/forgot", null, Map.of("email", email));
    }

    @When("user {string} changes their email to {string} with password {string}")
    public void userChangesEmail(String login, String email, String password) {
        requestMap(HttpMethod.PUT, "/user/email", login, Map.of("email", email, "password", password));
    }

    @When("user {string} asks for a new confirmation email")
    public void userAsksForConfirmation(String login) {
        requestText(HttpMethod.POST, "/user/email/resend", login, null);
    }

    @Then("the account of {string} has email {string} and pending email {string}")
    public void accountHasEmails(String login, String email, String pendingEmail) {
        requestMap(HttpMethod.GET, "/user/account", login, null);
        Map<?, ?> body = requireMapBody();
        assertEquals(login, body.get("login"));
        assertEquals(email, java.util.Objects.requireNonNullElse(body.get("email"), ""));
        assertEquals(pendingEmail, java.util.Objects.requireNonNullElse(body.get("pendingEmail"), ""));
    }

    @Then("the error code is {string}")
    public void errorCodeIs(String code) {
        assertEquals(code, requireMapBody().get("code"));
    }

    @When("user {string} adds a gig of {string} at {string}")
    public void userAddsGig(String login, String band, String venue) {
        Map<String, Object> body = gigPayload(null, venue);
        body.put("bands", List.of(band));
        requestMap(HttpMethod.POST, "/addGigToList", login, body);
        responseStatusIs(201);
        gigIds.put(login, String.valueOf(requireMapBody().get("id")));
    }

    @When("user {string} corrects their gig to {string} at {string}")
    public void userCorrectsGig(String login, String band, String venue) {
        Map<String, Object> body = gigPayload(gigId(login), venue);
        body.put("bands", List.of(band));
        requestMap(HttpMethod.POST, "/editGig", login, body);
        responseStatusIs(200);
    }

    @When("user {string} deletes their account with password {string}")
    public void userDeletesAccount(String login, String password) {
        ownerIds.put(login, jdbcClient.sql("select id::text from users where login = :login")
                .param("login", login).query(String.class).single());
        requestText(HttpMethod.POST, "/user/delete", login, Map.of("password", password));
    }

    @Then("nothing remains of user {string}")
    public void nothingRemains(String login) {
        for (String query : List.of("users where id", "gigs where user_id", "user_preferences where user_id",
                "account_tokens where user_id", "revoked_tokens where user_id",
                "gig_imports where user_id", "user_homes where user_id", "user_places where user_id")) {
            assertEquals(0, jdbcClient.sql("select count(*) from " + query + " = :id::uuid")
                    .param("id", ownerIds.get(login)).query(Integer.class).single(), query);
        }
    }

    @Then("artist {string} exists: {word}, venue {string} exists: {word}")
    public void artistAndVenueExist(String artist, String artistExists, String venue, String venueExists) {
        assertEquals(Boolean.valueOf(artistExists), jdbcClient.sql("select exists (select 1 from artists where name = :name)")
                .param("name", artist).query(Boolean.class).single());
        assertEquals(Boolean.valueOf(venueExists), jdbcClient.sql("select exists (select 1 from venues where name = :name)")
                .param("name", venue).query(Boolean.class).single());
    }

    @When("user {string} imports {int} gigs of {string} at {string} as {string}")
    public void userImports(String login, int count, String band, String venue, String importId) {
        importGigs(login, importId, java.util.stream.IntStream.range(0, count).mapToObj(index -> {
            Map<String, Object> gig = gigPayload(null, venue);
            gig.put("bands", List.of(band, "Guest " + index));
            return gig;
        }).toList());
    }

    @When("user {string} imports a valid gig and a gig without city as {string}")
    public void userImportsInvalid(String login, String importId) {
        Map<String, Object> invalid = gigPayload(null, "Somewhere");
        invalid.put("city", "");
        importGigs(login, importId, List.of(gigPayload(null, "Somewhere"), invalid));
    }

    private void importGigs(String login, String importId, List<Map<String, Object>> gigs) {
        requestText(HttpMethod.POST, "/gigs/import", login, Map.of("id", importUuid(importId), "gigs", gigs));
    }

    @When("user {string} cancels the import {string}")
    public void userCancelsImport(String login, String importId) {
        requestText(HttpMethod.DELETE, "/gigs/import?id=" + importUuid(importId), login, null);
    }

    private static java.util.UUID importUuid(String name) {
        return java.util.UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    @Then("the import saved {int} gigs")
    public void importSaved(int count) {
        assertEquals(200, lastResponse.getStatusCode().value(), responseBody());
        assertEquals(count, requireMapBody().get("count"));
    }

    @Then("user {string} has {int} gigs")
    public void userHasGigs(String login, int count) {
        requestText(HttpMethod.GET, "/getGigsByUserId", login, null);
        assertEquals(count, objectMapper.readValue(responseBody(), List.class).size());
    }

    @Then("the export of {string} holds {int} gigs")
    public void exportHolds(String login, int count) {
        requestText(HttpMethod.GET, "/gigs/export", login, null);
        assertEquals(200, lastResponse.getStatusCode().value(), responseBody());
        assertEquals(count, objectMapper.readValue(responseBody(), List.class).size());
    }

    @Then("the poster of {string} for {int} shows {string}")
    public void posterShows(String login, int year, String expected) {
        requestText(HttpMethod.GET, "/recap/gigs?year=" + year, login, null);
        assertEquals(200, lastResponse.getStatusCode().value(), responseBody());
        List<?> gigs = objectMapper.readValue(responseBody(), List.class);
        assertEquals(expected, gigs.stream()
                .map(gig -> ((List<?>) ((Map<?, ?>) gig).get("bands")).stream().map(String::valueOf)
                        .collect(Collectors.joining(" + ")))
                .collect(Collectors.joining(", ")));
    }

    @When("user {string} asks where the venue {string} and the city {string} are")
    public void userAsksPlaces(String login, String venue, String city) {
        requestText(HttpMethod.POST, "/suggestions/places", login,
                Map.of("venues", List.of(venue), "cities", List.of(city)));
    }

    @Then("the known places are {string} and {string}")
    public void knownPlacesAre(String venue, String country) {
        Map<?, ?> body = requireMapBody();
        String found = ((List<?>) body.get("venues")).stream().map(item -> (Map<?, ?>) item)
                .map(item -> item.get("name") + ", " + item.get("city") + ", " + item.get("country"))
                .collect(java.util.stream.Collectors.joining(" | "));
        assertEquals(venue, found);
        assertEquals(country, String.join(" | ", ((Map<?, ?>) body.get("countries")).values().stream()
                .map(String::valueOf).toList()));
    }

    @When("user {string} searches the {word} {string}")
    public void userSearchesSuggestions(String login, String kind, String text) {
        requestText(HttpMethod.GET, "/suggestions/" + kind + "?q=" + text, login, null);
    }

    @When("an unauthenticated client searches the artists")
    public void unauthenticatedClientSearches() {
        requestText(HttpMethod.GET, "/suggestions/artists?q=architects", null, null);
    }

    @Then("the gigs list is empty")
    public void gigsListIsEmpty() {
        assertEquals("[]", responseBody());
    }

    @Then("the suggestions are {string}")
    public void suggestionsAre(String expected) {
        assertEquals(200, lastResponse.getStatusCode().value(), responseBody());
        List<?> found = objectMapper.readValue(responseBody(), List.class);
        assertEquals(expected, found.stream()
                .map(item -> item instanceof Map<?, ?> venue
                        ? venue.get("name") + ", " + venue.get("city") + ", " + venue.get("country") : (String) item)
                .collect(java.util.stream.Collectors.joining(" | ")));
    }

    @When("user {string} fails to log in {int} times")
    public void userFailsToLogIn(String login, int times) {
        for (int i = 0; i < times; i++) {
            userLogsIn(login, "incorrect-password");
            responseStatusIs(404);
        }
    }

    @Then("the logout of {string} is in the database, without its token")
    public void logoutIsStored(String login) {
        assertEquals(1, jdbcClient.sql("""
                        select count(*) from revoked_tokens r join users u on u.id = r.user_id
                        where u.login = :login and r.token_hash <> :token
                        """)
                .param("login", login).param("token", tokens.get(login)).query(Integer.class).single());
    }

    @Then("emails are stored without their token")
    public void tokensAreHashed() {
        assertEquals(0, jdbcClient.sql("select count(*) from account_tokens where token_hash = :token")
                .param("token", emailToken).query(Integer.class).single());
    }

    private void register(String login, String password, String language, String currency) {
        Map<String, Object> body = new HashMap<>();
        body.put("login", login);
        body.put("password", password);
        if (language != null) {
            body.put("language", language);
        }
        if (currency != null) {
            body.put("currency", currency);
        }
        requestText(HttpMethod.POST, "/register", null, body);
    }

    void requestMap(HttpMethod method, String path, String login, Map<String, ?> body) {
        request(method, path, login, body);
    }

    void requestText(HttpMethod method, String path, String login, Object body) {
        request(method, path, login, body);
    }

    /** Answer to a request that this class could not send. */
    void receive(java.net.http.HttpResponse<String> response) {
        lastResponse = ResponseEntity.status(response.statusCode()).body(response.body());
    }

    private void request(HttpMethod method, String path, String login, Object body) {
        RestClient.RequestBodySpec request = restClient.method(method)
                .uri(path)
                .headers(headers -> headers.addAll(jsonHeaders(login)));
        if (body != null) {
            request.body(body);
        }
        lastResponse = request.exchange((clientRequest, clientResponse) -> {
            String payload;
            try {
                payload = new String(clientResponse.getBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            } catch (IOException exception) {
                throw new IllegalStateException("Unable to read HTTP response body", exception);
            }
            return ResponseEntity.status(clientResponse.getStatusCode())
                    .headers(headers -> headers.putAll(clientResponse.getHeaders()))
                    .body(payload);
        });
    }

    private HttpHeaders jsonHeaders(String login) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (login != null && tokens.containsKey(login)) {
            headers.setBearerAuth(tokens.get(login));
        }
        return headers;
    }

    private Map<String, Object> gigPayload(String id, String venue) {
        Map<String, Object> body = new HashMap<>();
        if (id != null) {
            body.put("id", id);
        }
        body.put("bands", List.of("Architects"));
        body.put("date", "2026-11-10");
        body.put("city", "Lille");
        body.put("country", "France");
        body.put("venue", venue);
        body.put("price", 35.0);
        return body;
    }

    private String gigId(String login) {
        String id = gigIds.get(login);
        assertNotNull(id, "No gig has been created for user " + login);
        return id;
    }

    Map requireMapBody() {
        assertNotNull(lastResponse);
        assertNotNull(lastResponse.getBody(), responseBody());
        try {
            return objectMapper.readValue(lastResponse.getBody(), Map.class);
        } catch (Exception exception) {
            throw new AssertionError("The response body is not valid JSON: " + responseBody(), exception);
        }
    }

    String responseBody() {
        return lastResponse == null ? null : lastResponse.getBody();
    }
}
