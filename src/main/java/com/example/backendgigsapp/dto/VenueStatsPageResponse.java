package com.example.backendgigsapp.dto;


import java.util.List;

public record VenueStatsPageResponse(
        List<VenueStat> content,
        int page,
        int size,
        boolean hasNext
) {
}
