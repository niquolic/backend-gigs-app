package com.example.backendgigsapp.dto;

/** Member who was at a concert. The review is null when they keep reviews private. */
public record Attendee(String login, boolean followed, Double rating, String review) {
}
