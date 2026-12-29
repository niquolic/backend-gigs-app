package com.example.backendgigsapp.steps;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** Map of the gigs. */
public class MapSteps {

    private final GigsAppSteps app;
    private final JdbcClient jdbcClient;

    public MapSteps(GigsAppSteps app, JdbcClient jdbcClient) {
        this.app = app;
        this.jdbcClient = jdbcClient;
    }

    @When("user {string} was in these cities:")
    public void userWasIn(String login, DataTable gigs) {
        for (Map<String, String> gig : gigs.asMaps()) {
            app.requestMap(HttpMethod.POST, "/addGigToList", login, Map.of("bands", List.of("Muse"), "venue", "Arena",
                    "date", gig.get("date"), "city", gig.get("city"), "country", gig.get("country"), "price", 0));
            app.responseStatusIs(201);
        }
    }

    @When("user {string} lives in {string}")
    public void userLivesIn(String login, String city) {
        userChoosesHome(login, largestCity(city));
    }

    @When("user {string} chooses the home {int}")
    public void userChoosesHome(String login, int cityId) {
        app.requestMap(HttpMethod.PUT, "/map/home", login, Map.of("cityId", cityId));
    }

    @When("user {string} forgets their home")
    public void userForgetsHome(String login) {
        app.requestMap(HttpMethod.DELETE, "/map/home", login, null);
    }

    @When("user {string} says that {string} in {string} is {string}")
    public void userPlaces(String login, String city, String country, String realCity) {
        userPlaces(login, city, country, largestCity(realCity));
    }

    @When("user {string} says that {string} in {string} is the city {int}")
    public void userPlaces(String login, String city, String country, int cityId) {
        app.requestMap(HttpMethod.PUT, "/map/places", login,
                Map.of("names", List.of(Map.of("city", city, "country", country)), "cityId", cityId));
    }

    @Then("the map shows {string}")
    public void mapShows(String expected) {
        assertEquals(expected, join("cities", city -> city.get("name") + " (" + placeOf(city).get("countryCode") + ") " + city.get("gigs")));
    }

    @Then("the countries of the map are {string}")
    public void countriesAre(String expected) {
        assertEquals(expected, join("countries", country -> country.get("code") + " " + country.get("gigs")));
    }

    @Then("the distances of the map are {string}")
    public void distancesAre(String expected) {
        assertEquals(expected, list("cities").stream().map(city -> city.get("name") + " " + city.get("distance"))
                .sorted().collect(Collectors.joining(", ")));
    }

    @Then("the member travelled about {int} km")
    public void travelledAbout(int expected) {
        assertEquals(expected, ((Number) app.requireMapBody().get("travelled")).doubleValue(), 5);
    }

    @Then("nothing is left to place")
    public void nothingLeft() {
        citiesLeftAre("");
    }

    @Then("the cities left to place are {string}")
    public void citiesLeftAre(String expected) {
        assertEquals(expected, list("unplaced").stream()
                .map(city -> ((Map<?, ?>) city.get("name")).get("city") + " " + city.get("reason"))
                .sorted(Comparator.naturalOrder()).collect(Collectors.joining(", ")));
    }

    @Then("the candidates for {string} start with {string}")
    public void candidatesStartWith(String city, String expected) {
        Map<?, ?> unplaced = list("unplaced").stream()
                .filter(item -> city.equals(((Map<?, ?>) item.get("name")).get("city"))).findFirst().orElseThrow();
        String regions = ((List<?>) unplaced.get("candidates")).stream()
                .map(place -> String.valueOf(((Map<?, ?>) place).get("region"))).collect(Collectors.joining(", "));
        assertTrue(regions.startsWith(expected), regions);
    }

    @Then("the first city found is {string} in {string}")
    public void firstCityFound(String name, String countryCode) {
        app.responseStatusIs(200);
        String start = app.responseBody().split("}")[0];
        assertTrue(start.contains("\"name\":\"" + name + "\"") && start.contains("\"countryCode\":\"" + countryCode + "\""), start);
    }

    @Then("no city is found")
    public void noCityFound() {
        app.responseStatusIs(200);
        assertEquals("[]", app.responseBody());
    }

    @Then("{string} has {int} choices of cities")
    public void choicesCount(String login, int count) {
        assertEquals(count, jdbcClient.sql("select count(*) from user_places p join users u on u.id = p.user_id where u.login = :login")
                .param("login", login).query(Integer.class).single());
    }

    private int largestCity(String name) {
        return jdbcClient.sql("select id from cities where name = :name order by population desc limit 1")
                .param("name", name).query(Integer.class).single();
    }

    private String join(String name, Function<Map<?, ?>, String> text) {
        return list(name).stream().map(text).collect(Collectors.joining(", "));
    }

    private List<Map<?, ?>> list(String name) {
        return ((List<?>) app.requireMapBody().get(name)).stream().<Map<?, ?>>map(item -> (Map<?, ?>) item).toList();
    }

    private static Map<?, ?> placeOf(Map<?, ?> city) {
        return (Map<?, ?>) city.get("place");
    }
}
