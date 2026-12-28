package com.example.backendgigsapp.dto;

import com.example.backendgigsapp.entity.UserPreferencesEntity;

public record UserPreferencesResponse(String language, String currency, String theme) {

    public static UserPreferencesResponse from(UserPreferencesEntity preferences) {
        return new UserPreferencesResponse(preferences.getLanguage(), preferences.getCurrency(), preferences.getTheme());
    }
}
