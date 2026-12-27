package com.example.backendgigsapp.dto;

/** Another user in a list: only users whose profile is public appear there. */
public record Member(String login, long totalGigs, boolean followed) {
}
