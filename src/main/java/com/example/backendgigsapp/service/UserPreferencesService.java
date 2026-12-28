package com.example.backendgigsapp.service;

import com.example.backendgigsapp.entity.UserPreferencesEntity;
import com.example.backendgigsapp.repository.UserPreferencesRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class UserPreferencesService {

    private static final String DEFAULT_LANGUAGE = "en";
    private static final String DEFAULT_CURRENCY = "EUR";
    private static final String DEFAULT_THEME = "light";

    private final UserPreferencesRepository userPreferencesRepository;

    public UserPreferencesService(UserPreferencesRepository userPreferencesRepository) {
        this.userPreferencesRepository = userPreferencesRepository;
    }

    public UserPreferencesEntity createForUser(UUID userId, String language, String currency) {
        return userPreferencesRepository.save(preferences(userId, language, currency, null));
    }

    public UserPreferencesEntity getForUser(UUID userId) {
        return userPreferencesRepository.findById(userId)
                .orElseGet(() -> preferences(userId, null, null, null));
    }

    /** Without a theme, the current one stays: the mobile application does not know it. */
    public UserPreferencesEntity updateForUser(UUID userId, String language, String currency, String theme) {
        String newTheme = theme != null ? theme : getForUser(userId).getTheme();
        return userPreferencesRepository.save(preferences(userId, language, currency, newTheme));
    }

    private UserPreferencesEntity preferences(UUID userId, String language, String currency, String theme) {
        UserPreferencesEntity preferences = new UserPreferencesEntity();
        preferences.setUserId(userId);
        preferences.setLanguage(language != null ? language : DEFAULT_LANGUAGE);
        preferences.setCurrency(currency != null ? currency : DEFAULT_CURRENCY);
        preferences.setTheme(theme != null ? theme : DEFAULT_THEME);
        return preferences;
    }
}
