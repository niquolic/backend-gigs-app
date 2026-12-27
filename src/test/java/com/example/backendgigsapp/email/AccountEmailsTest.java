package com.example.backendgigsapp.email;

import com.example.backendgigsapp.config.AccountProperties;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountEmailsTest {

    private final AccountEmails emails = new AccountEmails(new AccountProperties("gigs@web.test", "http://web.test/",
            Duration.ofHours(24), Duration.ofMinutes(30), Duration.ZERO, 5, 5, Duration.ofMinutes(15)), new EmailTemplate());

    @Test
    void everyTextExistsInBothLanguages() throws IOException {
        Properties french = texts("fr");
        Properties english = texts("en");
        assertEquals(french.keySet(), english.keySet());
        for (Properties language : List.of(french, english)) {
            // A straight apostrophe silently disappears from the text and disables its {0}.
            language.forEach((key, text) -> assertFalse(text.toString().contains("'"), "Straight apostrophe in " + key));
        }
    }

    @Test
    void valuesReachBothVersions() {
        EmailMessage message = emails.resetPassword("a@mail.test", "alice", "fr", "token");
        assertEquals("Réinitialisation de votre mot de passe", message.subject());
        for (String content : List.of(message.text(), message.html())) {
            assertTrue(content.contains("Bonjour alice,"));
            assertTrue(content.contains("votre identifiant de connexion est\u00a0: alice"));
            assertTrue(content.contains("30 minutes"));
            assertTrue(content.contains("http://web.test/reset-password?lang=fr#token"));
        }
    }

    @Test
    void otherLanguagesReadEnglish() {
        assertEquals("Confirm your email address", emails.confirmEmail("a@mail.test", "de", "token").subject());
        assertEquals("Confirmez votre adresse email", emails.confirmEmail("a@mail.test", "fr-CA", "token").subject());
    }

    @Test
    void loginIsNeverReadAsHtmlNorAsPlaceholder() {
        String html = emails.passwordChanged("a@mail.test", "<b>{footer}$1</b>", "en").html();
        assertTrue(html.contains("Hello &lt;b&gt;{footer}$1&lt;/b&gt;,"));
    }

    private static Properties texts(String language) throws IOException {
        Properties properties = new Properties();
        try (var stream = AccountEmailsTest.class.getResourceAsStream("/emails/account_" + language + ".properties")) {
            properties.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
        }
        return properties;
    }
}
