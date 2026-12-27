package com.example.backendgigsapp.email;

import com.example.backendgigsapp.config.AccountProperties;
import org.springframework.stereotype.Component;

import java.util.Locale;

/** Emails about the account, in the language of the user. Their texts are in resources/emails. */
@Component
public class AccountEmails {

    private final AccountProperties properties;
    private final EmailTemplate template;

    public AccountEmails(AccountProperties properties, EmailTemplate template) {
        this.properties = properties;
        this.template = template;
    }

    /** Does not name the account: the address may belong to someone else until it is confirmed. */
    public EmailMessage confirmEmail(String to, String language, String token) {
        Locale locale = localeOf(language);
        return template.email("confirm", to, locale)
                .link(link("/confirm-email", locale, token))
                .note(properties.confirmationLifetime().toHours())
                .build();
    }

    public EmailMessage resetPassword(String to, String login, String language, String token) {
        Locale locale = localeOf(language);
        return template.email("reset", to, locale)
                .greeting(login)
                .body(login)
                .link(link("/reset-password", locale, token))
                .note(properties.resetLifetime().toMinutes())
                .build();
    }

    public EmailMessage passwordChanged(String to, String login, String language) {
        return template.email("password-changed", to, localeOf(language)).greeting(login).build();
    }

    /** Sent to the former address. */
    public EmailMessage emailChanged(String to, String login, String language) {
        return template.email("email-changed", to, localeOf(language)).greeting(login).build();
    }

    public EmailMessage accountDeleted(String to, String login, String language) {
        return template.email("deleted", to, localeOf(language)).greeting(login).build();
    }

    // After "#", the token never reaches the server logs nor the Referer header.
    private String link(String path, Locale locale, String token) {
        return properties.webUrl().replaceAll("/+$", "") + path + "?lang=" + locale.getLanguage() + "#" + token;
    }

    private static Locale localeOf(String language) {
        return language != null && language.startsWith("fr") ? Locale.FRENCH : Locale.ENGLISH;
    }
}
