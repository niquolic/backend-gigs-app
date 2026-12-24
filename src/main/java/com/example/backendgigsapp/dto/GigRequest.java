package com.example.backendgigsapp.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/**
 * HTTP input DTO. Ownership is deliberately not accepted from the client;
 * the service always takes the user ID from the authenticated principal.
 */
public record GigRequest(
        String id,
        @NotEmpty(message = "At least one band is required")
        @Size(max = 100, message = "A gig cannot have more than 100 bands")
        List<@NotBlank @Size(max = 200, message = "A band name must not exceed 200 characters") String> bands,
        @NotNull(message = "A date is required") LocalDate date,
        @NotBlank(message = "A city is required")
        @Size(max = 200, message = "The city must not exceed 200 characters") String city,
        @NotBlank(message = "A country is required")
        @Size(max = 200, message = "The country must not exceed 200 characters") String country,
        @NotBlank(message = "A venue is required")
        @Size(max = 200, message = "The venue must not exceed 200 characters") String venue,
        @PositiveOrZero(message = "Price must be zero or greater")
        @DecimalMax(value = "1000000", message = "Price must not exceed 1,000,000") Double price,
        // From 0.5 to 5 stars by half star, or null when the gig is not rated.
        Double rating,
        @Size(max = 2000, message = "The review must not exceed 2000 characters") String review
) {

    @AssertTrue(message = "The rating must be between 0.5 and 5, by half star")
    @JsonIgnore
    public boolean isRatingValid() {
        return rating == null || (rating >= 0.5 && rating <= 5 && rating * 2 == Math.rint(rating * 2));
    }
}
