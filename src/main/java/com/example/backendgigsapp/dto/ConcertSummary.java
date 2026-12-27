package com.example.backendgigsapp.dto;

import java.time.LocalDate;
import java.util.List;

/** One evening at a venue, put together from the gigs of several members. */
public record ConcertSummary(LocalDate date, String venue, String city, String country, List<String> bands,
                             long members, Double averageRating) {
}
