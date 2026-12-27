package com.example.backendgigsapp.dto;

import java.time.LocalDate;
import java.util.List;

/** Gig as the other users see it: without price nor IDs. The review is null when its owner keeps reviews private. */
public record PublicGig(List<String> bands, LocalDate date, String venue, String city, String country,
                        Double rating, String review) {
}
