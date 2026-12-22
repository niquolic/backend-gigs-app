package com.example.backendgigsapp.dto;

import com.example.backendgigsapp.entity.StatsVenuesEntity;

import java.util.List;

public record VenueStatsPageResponse(
        List<StatsVenuesEntity> content,
        int page,
        int size,
        boolean hasNext
) {
}
