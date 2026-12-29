package com.example.backendgigsapp.dto;

import jakarta.validation.constraints.NotNull;

/** What the other users can see. Prices and the email address are never part of a profile. */
public record ProfileSettings(
        @NotNull(message = "isPublic is required") Boolean isPublic,
        @NotNull(message = "showReviews is required") Boolean showReviews,
        @NotNull(message = "showUpcoming is required") Boolean showUpcoming,
        /* Badge of the subscribers. Null in a request keeps the current choice. */
        Boolean showSupport
) {
}
