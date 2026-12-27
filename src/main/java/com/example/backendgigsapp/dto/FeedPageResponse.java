package com.example.backendgigsapp.dto;

import java.util.List;

public record FeedPageResponse(List<FeedGig> content, int page, int size, boolean hasNext) {
}
