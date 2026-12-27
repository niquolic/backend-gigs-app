package com.example.backendgigsapp.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/** Gig of someone the user follows. */
public record FeedGig(String login, @JsonUnwrapped PublicGig gig) {
}
