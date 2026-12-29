package com.example.backendgigsapp.service;

import com.example.backendgigsapp.entity.UserPreferencesEntity;
import com.example.backendgigsapp.exception.ApiException;
import com.example.backendgigsapp.repository.SubscriptionRepository;
import com.example.backendgigsapp.repository.UserPreferencesRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class UserPreferencesService {

    private static final String DEFAULT_LANGUAGE = "en";
    private static final String DEFAULT_CURRENCY = "EUR";

    private final UserPreferencesRepository userPreferencesRepository;
    private final SubscriptionRepository subscriptionRepository;

    public UserPreferencesService(UserPreferencesRepository userPreferencesRepository,
                                  SubscriptionRepository subscriptionRepository) {
        this.userPreferencesRepository = userPreferencesRepository;
        this.subscriptionRepository = subscriptionRepository;
    }

    public UserPreferencesEntity createForUser(UUID userId, String language, String currency) {
        return userPreferencesRepository.save(preferences(userId, language, currency, null));
    }

    public UserPreferencesEntity getForUser(UUID userId) {
        return userPreferencesRepository.findById(userId)
                .orElseGet(() -> preferences(userId, null, null, null));
    }

    /**
     * Theme to show. The one of a former subscriber goes back to the default one, but their choice is kept: it is
     * there again if they come back.
     */
    public String shownTheme(UserPreferencesEntity preferences) {
        String theme = preferences.getTheme();
        return Themes.isFree(theme) || subscriptionRepository.hasAccess(preferences.getUserId())
                ? theme : Themes.DEFAULT;
    }

    /** Without a theme, the current one stays: the mobile application does not know it. */
    public UserPreferencesEntity updateForUser(UUID userId, String language, String currency, String theme) {
        UserPreferencesEntity current = getForUser(userId);
        String currentTheme = current.getTheme();
        // The website sends the theme it shows with every change: this must not replace the choice that is kept.
        String newTheme = theme == null || theme.equals(shownTheme(current)) ? currentTheme : theme;
        if (!newTheme.equals(currentTheme) && !Themes.isFree(newTheme) && !subscriptionRepository.hasAccess(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "SUBSCRIPTION_REQUIRED", "This needs a subscription.");
        }
        return userPreferencesRepository.save(preferences(userId, language, currency, newTheme));
    }

    private UserPreferencesEntity preferences(UUID userId, String language, String currency, String theme) {
        UserPreferencesEntity preferences = new UserPreferencesEntity();
        preferences.setUserId(userId);
        preferences.setLanguage(language != null ? language : DEFAULT_LANGUAGE);
        preferences.setCurrency(currency != null ? currency : DEFAULT_CURRENCY);
        preferences.setTheme(theme != null ? theme : Themes.DEFAULT);
        return preferences;
    }
}
