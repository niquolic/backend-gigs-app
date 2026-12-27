package com.example.backendgigsapp.dto;

import java.util.List;

public record VenueResponse(String name, String city, String country, CommunityStats stats, List<BandStat> topBands,
                            ConcertsPageResponse concerts) {
}
