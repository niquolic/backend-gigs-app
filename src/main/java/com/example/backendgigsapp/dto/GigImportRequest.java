package com.example.backendgigsapp.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** Gigs of a file, already checked by the user. The client chooses the ID and keeps it when it tries again. */
public record GigImportRequest(
        @NotNull(message = "An import ID is required") UUID id,
        @NotEmpty(message = "At least one gig is required")
        @Size(max = 2000, message = "An import cannot have more than 2000 gigs")
        List<@NotNull @Valid GigRequest> gigs
) {
}
