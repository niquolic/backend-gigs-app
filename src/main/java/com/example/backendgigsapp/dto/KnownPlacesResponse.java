package com.example.backendgigsapp.dto;

import java.util.List;
import java.util.Map;

/** Places that were recognised. The countries are given by city. */
public record KnownPlacesResponse(List<VenueSuggestion> venues, Map<String, String> countries) {
}
