package com.example.backendgigsapp.dto;

import java.util.List;

public record CountryStatsPageResponse(
        List<CountryStat> content,
        int page,
        int size,
        boolean hasNext
) {
}
