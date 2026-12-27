package com.example.backendgigsapp.dto;

import java.util.List;

public record ConcertsPageResponse(List<ConcertSummary> content, int page, int size, boolean hasNext) {
}
