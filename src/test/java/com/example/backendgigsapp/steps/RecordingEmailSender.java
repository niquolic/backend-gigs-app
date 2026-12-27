package com.example.backendgigsapp.steps;

import com.example.backendgigsapp.email.EmailMessage;
import com.example.backendgigsapp.email.EmailSender;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.MailSendException;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Mailbox of the tests. Addresses starting with "broken" behave like a provider that is down. */
@Primary
public class RecordingEmailSender implements EmailSender {

    private final List<EmailMessage> messages = new CopyOnWriteArrayList<>();

    @Override
    public void send(EmailMessage message) {
        if (message.to().startsWith("broken")) {
            throw new MailSendException("Provider down");
        }
        messages.add(message);
    }

    public EmailMessage last(String address) {
        return messages.reversed().stream().filter(message -> message.to().equals(address)).findFirst().orElse(null);
    }

    public int count(String address) {
        return (int) messages.stream().filter(message -> message.to().equals(address)).count();
    }
}
