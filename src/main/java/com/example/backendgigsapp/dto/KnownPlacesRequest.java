package com.example.backendgigsapp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Venues without a city, and cities without a country. */
public record KnownPlacesRequest(
        @NotNull @Size(max = 2000) List<@NotBlank @Size(max = 200) String> venues,
        @NotNull @Size(max = 2000) List<@NotBlank @Size(max = 200) String> cities
) {
}
