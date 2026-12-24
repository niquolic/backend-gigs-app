package com.example.backendgigsapp.mapper;

import com.example.backendgigsapp.dto.GigResponse;
import com.example.backendgigsapp.entity.ArtistEntity;
import com.example.backendgigsapp.entity.GigsEntity;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface GigMapper {

    @Mapping(target = "bands", source = "artists")
    @Mapping(target = "venue", source = "venue.name")
    @Mapping(target = "city", source = "venue.city")
    @Mapping(target = "country", source = "venue.country")
    GigResponse toResponse(GigsEntity entity);

    List<GigResponse> toResponses(List<GigsEntity> entities);

    default String toName(ArtistEntity artist) {
        return artist.getName();
    }
}
