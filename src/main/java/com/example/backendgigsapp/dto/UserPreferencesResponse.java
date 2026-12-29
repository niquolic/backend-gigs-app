package com.example.backendgigsapp.dto;

import com.example.backendgigsapp.entity.UserPreferencesEntity;

public record UserPreferencesResponse(String language, String currency, String theme) {

    /** The shown theme can differ from the saved one: see UserPreferencesService. */
    public static UserPreferencesResponse from(UserPreferencesEntity preferences, String shownTheme) {
        return new UserPreferencesResponse(preferences.getLanguage(), preferences.getCurrency(), shownTheme);
    }
}
