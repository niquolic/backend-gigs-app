package com.example.backendgigsapp.dto;

import com.example.backendgigsapp.entity.StatsYearsEntity;

import java.util.List;

public record YearStatsPageResponse(
        List<StatsYearsEntity> content,
        int page,
        int size,
        boolean hasNext
) {
}
