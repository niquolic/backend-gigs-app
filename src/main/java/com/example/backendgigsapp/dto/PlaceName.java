package com.example.backendgigsapp.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** City as a member wrote it. */
public record PlaceName(@NotBlank @Size(max = 200) String city, @NotBlank @Size(max = 200) String country) {
}
