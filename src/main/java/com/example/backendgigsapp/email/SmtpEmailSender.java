package com.example.backendgigsapp.email;

import com.example.backendgigsapp.config.AccountProperties;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** Plain SMTP, so that changing provider is only a matter of configuration. */
@Component
public class SmtpEmailSender implements EmailSender {

    private final JavaMailSender mailSender;
    private final AccountProperties properties;

    public SmtpEmailSender(JavaMailSender mailSender, AccountProperties properties) {
        this.mailSender = mailSender;
        this.properties = properties;
    }

    @Override
    public void send(EmailMessage message) {
        mailSender.send(mimeMessage -> {
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            helper.setFrom(properties.mailFrom());
            // Some providers replace the sender: answers must still reach us.
            helper.setReplyTo(properties.mailFrom());
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            helper.setText(message.text(), message.html());
        });
    }
}
