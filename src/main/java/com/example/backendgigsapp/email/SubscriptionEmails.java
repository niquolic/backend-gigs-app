package com.example.backendgigsapp.email;

import com.example.backendgigsapp.billing.Plan;
import com.example.backendgigsapp.billing.SubscriptionState;
import com.example.backendgigsapp.config.AccountProperties;
import org.springframework.stereotype.Component;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Currency;
import java.util.Locale;

/** Emails about the subscription: the lasting copies that the law asks for. Their texts are in resources/emails. */
@Component
public class SubscriptionEmails {

    /** The seller is in France: the dates of the contract are too. */
    private static final ZoneId ZONE = ZoneId.of("Europe/Paris");

    private final AccountProperties properties;
    private final EmailTemplate template;

    public SubscriptionEmails(AccountProperties properties, EmailTemplate template) {
        this.properties = properties;
        this.template = template;
    }

    public EmailMessage subscribed(String to, String language, SubscriptionState state) {
        Locale locale = AccountEmails.localeOf(language);
        return template.email(state.plan() == Plan.YEARLY ? "subscribed-yearly" : "subscribed-monthly", to, locale)
                .body(money(state.amount(), state.currency(), locale), date(state.currentPeriodEnd(), locale))
                .link(properties.webUrl() + "/legal/terms?lang=" + locale.getLanguage())
                // The website only shows this link to members who are logged in.
                .note(properties.webUrl() + "/dashboard/subscription/withdraw?lang=" + locale.getLanguage())
                .build();
    }

    /** Sent before a year renews. */
    public EmailMessage renewsSoon(String to, String language, SubscriptionState state) {
        Locale locale = AccountEmails.localeOf(language);
        return template.email("renews-soon", to, locale)
                .body(date(state.currentPeriodEnd(), locale), money(state.amount(), state.currency(), locale))
                .link(properties.webUrl() + "/dashboard/subscription/cancel?lang=" + locale.getLanguage())
                .build();
    }

    public EmailMessage cancelled(String to, String language, SubscriptionState state) {
        Locale locale = AccountEmails.localeOf(language);
        return template.email("cancelled", to, locale)
                .body(date(state.endsAt() == null ? state.currentPeriodEnd() : state.endsAt(), locale))
                .build();
    }

    public EmailMessage withdrawn(String to, String language, String name, SubscriptionState state, long refunded,
                                  Instant declaredAt) {
        Locale locale = AccountEmails.localeOf(language);
        return template.email("withdrawn", to, locale)
                .body(name, date(state.startedAt(), locale), dateAndTime(declaredAt, locale),
                        money(refunded, state.currency(), locale))
                .build();
    }

    private static String money(long amount, String currency, Locale locale) {
        NumberFormat format = NumberFormat.getCurrencyInstance(locale);
        format.setCurrency(Currency.getInstance(currency));
        format.setMinimumFractionDigits(2);
        return format.format(amount / 100.0);
    }

    private static String date(Instant instant, Locale locale) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(instant.atZone(ZONE));
    }

    private static String dateAndTime(Instant instant, Locale locale) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.LONG).withLocale(locale)
                .format(instant.atZone(ZONE));
    }
}
