package com.smartcart_ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${app.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    public EmailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void sendPasswordResetEmail(String email, String token) {

        String resetLink = frontendUrl
                + "/reset-password?token=" + token;

        SimpleMailMessage message = new SimpleMailMessage();

        message.setTo(email);
        message.setSubject("SmartCart AI - Password Reset");
        message.setText(
                "Hello,\n\n"
                + "We received a request to reset your SmartCart AI password.\n\n"
                + "Use the link below to create a new password:\n"
                + resetLink + "\n\n"
                + "This link expires in 15 minutes and can only be used once.\n\n"
                + "If you did not request this change, you can ignore this email.\n\n"
                + "SmartCart AI Team"
        );

        mailSender.send(message);
    }
}
