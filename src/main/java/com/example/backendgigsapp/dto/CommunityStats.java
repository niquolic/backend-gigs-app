package com.example.backendgigsapp.dto;

/** What the members whose profile is public did together. The average is null without any rating. */
public record CommunityStats(long members, long concerts, long ratings, Double averageRating) {
}
