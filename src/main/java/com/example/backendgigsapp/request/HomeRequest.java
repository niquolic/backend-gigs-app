package com.example.backendgigsapp.request;

import jakarta.validation.constraints.NotNull;

public record HomeRequest(@NotNull Integer cityId) {
}
