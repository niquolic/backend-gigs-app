package com.example.backendgigsapp.request;

import com.example.backendgigsapp.service.Themes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UserPreferencesRequest(
        @NotBlank
        @Pattern(regexp = "^(fr|en)$")
        String language,

        @NotBlank
        @Pattern(regexp = "^[A-Z]{3}$")
        String currency,

        // Optional: the mobile application does not send it. The current theme then stays.
        @Pattern(regexp = Themes.PATTERN)
        String theme
) {
}
