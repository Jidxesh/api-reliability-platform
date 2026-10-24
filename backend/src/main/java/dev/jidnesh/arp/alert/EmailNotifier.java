package dev.jidnesh.arp.alert;

import dev.jidnesh.arp.config.ArpProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Enabled when {@code spring.mail.host} is set (Mailpit locally, any SMTP relay in production). */
@Component
@ConditionalOnProperty(prefix = "spring.mail", name = "host")
public class EmailNotifier implements AlertNotifier {

    private final JavaMailSender mail;
    private final String from;

    public EmailNotifier(JavaMailSender mail, ArpProperties props) {
        this.mail = mail;
        this.from = props.alerts().emailFrom();
    }

    @Override
    public AlertChannel channel() {
        return AlertChannel.EMAIL;
    }

    @Override
    public void send(AlertMessage m) {
        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setFrom(from);
        msg.setTo(m.recipientEmail());
        msg.setSubject(m.subject());
        msg.setText(m.body());
        mail.send(msg);
    }
}
