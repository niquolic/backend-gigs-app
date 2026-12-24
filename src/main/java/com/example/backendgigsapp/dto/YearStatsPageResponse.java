package com.example.backendgigsapp.dto;


import java.util.List;

public record YearStatsPageResponse(
        List<YearStat> content,
        int page,
        int size,
        boolean hasNext
) {
}
