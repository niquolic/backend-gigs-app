package com.example.backendgigsapp.dto;

import java.util.List;

/** The summary is null when no other member can be shown. */
public record ConcertResponse(ConcertSummary summary, List<Attendee> attendees) {
}
