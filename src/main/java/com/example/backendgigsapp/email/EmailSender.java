package com.example.backendgigsapp.email;

import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;

public interface EmailSender {

    /** @throws MailException when the provider does not accept the email */
    void send(EmailMessage message);

    /** Returns whether the email was sent. A failure goes to the logs. */
    default boolean trySend(EmailMessage message) {
        try {
            send(message);
            return true;
        } catch (MailException exception) {
            // Neither the address nor the link goes to the logs; provider messages can repeat the address.
            LoggerFactory.getLogger(EmailSender.class).error("Email not sent: \"{}\" ({})", message.subject(),
                    exception.getClass().getSimpleName());
            return false;
        }
    }
}
