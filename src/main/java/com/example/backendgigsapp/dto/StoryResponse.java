package com.example.backendgigsapp.dto;

import java.util.List;

/**
 * What the images to share can show, for a year or for all of them. No price: these images are made to be published.
 * months goes from January to December.
 */
public record StoryResponse(long totalGigs, long bands, long venues, long cities, long countries, List<Long> months,
                            List<BandStat> topBands, VenueStat topVenue) {
}
