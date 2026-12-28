package com.example.backendgigsapp.dto;

/** Artist with the average rating of the gigs where the user saw them. */
public record RatedBand(String band, double average, long count) {
}
