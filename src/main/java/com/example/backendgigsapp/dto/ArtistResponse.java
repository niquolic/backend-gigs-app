package com.example.backendgigsapp.dto;

public record ArtistResponse(String name, CommunityStats stats, ConcertsPageResponse concerts) {
}
