package com.example.backendgigsapp.dto;


import java.util.List;

public record BandStatsPageResponse(
        List<BandStat> content,
        int page,
        int size,
        boolean hasNext
) {
}
