package com.example.backendgigsapp.dto;

/** City of the list. The region, or the department in France, tells two cities of the same name apart; it can be empty. */
public record Place(int id, String name, String region, String countryCode, double latitude, double longitude) {
}
