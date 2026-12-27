package com.example.backendgigsapp.email;

public interface EmailSender {

    /** @throws org.springframework.mail.MailException when the provider does not accept the email */
    void send(EmailMessage message);
}
