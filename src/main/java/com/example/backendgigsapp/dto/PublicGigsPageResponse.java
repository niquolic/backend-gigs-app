package com.example.backendgigsapp.dto;

import java.util.List;

public record PublicGigsPageResponse(List<PublicGig> content, int page, int size, boolean hasNext) {
}
