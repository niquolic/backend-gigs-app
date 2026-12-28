package com.example.backendgigsapp.steps;

import io.cucumber.java.en.When;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/** Requests that a normal client never sends. */
public class SecuritySteps {

    private final int port;
    private final GigsAppSteps app;

    public SecuritySteps(@Value("${local.server.port}") int port, GigsAppSteps app) {
        this.port = port;
        this.app = app;
    }

    @When("user {string} calls {string} {string}")
    public void userCalls(String login, String method, String path) {
        app.requestText(HttpMethod.valueOf(method), path, login, null);
    }

    @When("a stranger sends {int} characters to {string}")
    public void strangerSends(int length, String path) {
        app.requestText(HttpMethod.POST, path, null, "x".repeat(length));
    }

    @When("user {string} registers with {int} times {string}")
    public void userRegistersWithLongPassword(String login, int times, String character) {
        app.userRegisters(login, character.repeat(times));
    }

    @When("the page {string} asks to call {string}")
    public void pageAsksToCall(String origin, String path) throws IOException, InterruptedException {
        // A browser asks first, and only a browser sends an origin.
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .header("Origin", origin).header("Access-Control-Request-Method", "GET").build();
        try (HttpClient client = HttpClient.newHttpClient()) {
            app.receive(client.send(request, HttpResponse.BodyHandlers.ofString()));
        }
    }
}
