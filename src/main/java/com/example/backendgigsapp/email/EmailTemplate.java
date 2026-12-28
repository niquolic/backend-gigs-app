package com.example.backendgigsapp.email;

import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Common layout of every email, as HTML and as plain text. */
@Component
public class EmailTemplate {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z]+)}");

    // Mail clients ignore most of CSS: tables and inline styles are the only layout they all display.
    private static final String LAYOUT = """
            <!DOCTYPE html>
            <html lang="{lang}">
            <head>
              <meta charset="UTF-8">
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <title>{subject}</title>
            </head>
            <body style="background:#f1f5f9;margin:0;padding:0">
            <div style="display:none;max-height:0;overflow:hidden">{preview}</div>
            <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#f1f5f9"><tr><td align="center" style="padding:32px 16px">
              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="font-family:Arial,Helvetica,sans-serif;max-width:600px;text-align:left">
                <tr><td style="background:#0b1120;border-radius:12px 12px 0 0;color:#ffffff;font-size:22px;font-weight:bold;padding:24px 32px">&#9835;&nbsp;showmory</td></tr>
                <tr><td style="background:#ffffff;border-radius:0 0 12px 12px;color:#334155;font-size:16px;line-height:26px;padding:32px">
                  <h1 style="color:#0f172a;font-size:24px;line-height:32px;margin:0 0 24px">{subject}</h1>
                  <p style="margin:0 0 16px">{greeting}</p>
                  {body}
                  {action}
                  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="margin:24px 0"><tr><td style="background:#f8fafc;border-left:4px solid #615fff;color:#475569;font-size:14px;line-height:22px;padding:16px 20px 4px">
                    {note}
                  </td></tr></table>
                  <p style="margin:0">{closing}<br><strong style="color:#0f172a">{signature}</strong></p>
                </td></tr>
                <tr><td style="color:#64748b;font-size:12px;line-height:18px;padding:24px 32px;text-align:center">
                  <p style="margin:0 0 8px">{footer}</p>
                  <p style="margin:0">{tagline}</p>
                </td></tr>
              </table>
            </td></tr></table>
            </body>
            </html>
            """;

    private static final String ACTION = """
            <table role="presentation" cellpadding="0" cellspacing="0" style="margin:28px 0"><tr><td style="background:#4f46e5;border-radius:8px">
              <a href="{link}" style="color:#ffffff;display:inline-block;font-size:16px;font-weight:bold;padding:14px 28px;text-decoration:none">{label}</a>
            </td></tr></table>
            <p style="color:#64748b;font-size:13px;line-height:20px;margin:0">{help}<br><a href="{link}" style="color:#4f46e5;word-break:break-all">{link}</a></p>
            """;

    private final ResourceBundleMessageSource texts = new ResourceBundleMessageSource();

    public EmailTemplate() {
        texts.setBasename("emails/account");
        texts.setDefaultEncoding("UTF-8");
        texts.setFallbackToSystemLocale(false);
        texts.setAlwaysUseMessageFormat(true);
    }

    /** Starts the email whose texts begin with this name. */
    Builder email(String name, String to, Locale locale) {
        return new Builder(name, to, locale);
    }

    final class Builder {
        private final String name;
        private final String to;
        private final Locale locale;
        private String greeting;
        private String body;
        private String note;
        private String link;

        private Builder(String name, String to, Locale locale) {
            this.name = name;
            this.to = to;
            this.locale = locale;
            this.greeting = text("greeting");
            this.body = text(name + ".body");
            this.note = text(name + ".note");
        }

        Builder greeting(String login) {
            greeting = text("greeting.named", login);
            return this;
        }

        Builder body(Object... values) {
            body = text(name + ".body", values);
            return this;
        }

        Builder note(Object... values) {
            note = text(name + ".note", values);
            return this;
        }

        Builder link(String value) {
            link = value;
            return this;
        }

        EmailMessage build() {
            String subject = text(name + ".subject");
            return new EmailMessage(to, subject, plainText(), html(subject));
        }

        private String plainText() {
            String action = link == null ? "" : text(name + ".action") + "\n" + link + "\n\n";
            return greeting + "\n\n" + body + "\n\n" + action + note + "\n\n"
                    + text("closing") + "\n" + text("signature") + "\n\n--\n" + text("footer") + "\n";
        }

        private String html(String subject) {
            String action = link == null ? "" : fill(ACTION,
                    "link", escape(link),
                    "label", escape(text(name + ".action")),
                    "help", escape(text("link.help")));
            return fill(LAYOUT,
                    "lang", locale.getLanguage(),
                    "subject", escape(subject),
                    "preview", escape(text(name + ".preview")),
                    "greeting", escape(greeting),
                    "body", paragraphs(body, 16),
                    "action", action,
                    "note", paragraphs(note, 12),
                    "closing", escape(text("closing")),
                    "signature", escape(text("signature")),
                    "footer", escape(text("footer")),
                    "tagline", escape(text("tagline")));
        }

        private String text(String key, Object... values) {
            return texts.getMessage(key, values, locale);
        }
    }

    private static String paragraphs(String text, int margin) {
        return Arrays.stream(text.split("\n\n"))
                .map(paragraph -> "<p style=\"margin:0 0 " + margin + "px\">" + escape(paragraph) + "</p>")
                .collect(Collectors.joining("\n"));
    }

    /** One pass over the template, so that a value containing "{...}" is never replaced in turn. */
    private static String fill(String template, String... namesAndValues) {
        Map<String, String> values = new HashMap<>();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            values.put(namesAndValues[i], namesAndValues[i + 1]);
        }
        return PLACEHOLDER.matcher(template)
                .replaceAll(match -> Matcher.quoteReplacement(values.get(match.group(1))));
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscape(text, "UTF-8");
    }
}
