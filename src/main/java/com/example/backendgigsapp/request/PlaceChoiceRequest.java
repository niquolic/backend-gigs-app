package com.example.backendgigsapp.request;

import com.example.backendgigsapp.dto.PlaceName;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Says which city these names are. */
public record PlaceChoiceRequest(
        @NotEmpty @Size(max = 50) List<@NotNull @Valid PlaceName> names,
        @NotNull Integer cityId
) {
}
