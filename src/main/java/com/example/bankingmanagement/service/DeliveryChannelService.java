package com.example.bankingmanagement.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeliveryChannelService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${app.mail.from:no-reply@novabank.local}")
    private String mailFrom;

    @Value("${app.sms.twilio.enabled:false}")
    private boolean twilioEnabled;

    @Value("${app.sms.twilio.account-sid:}")
    private String twilioSid;

    @Value("${app.sms.twilio.auth-token:}")
    private String twilioToken;

    @Value("${app.sms.twilio.from-number:}")
    private String twilioFrom;

    public void sendEmail(String to, String subject, String body) {
        if (!mailEnabled) {
            log.debug("[MAIL DISABLED] To={}, Subject={}", to, subject);
            return;
        }
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            log.warn("JavaMailSender bean unavailable; skipping SMTP email to {}", to);
            return;
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(mailFrom);
            msg.setTo(to);
            msg.setSubject(subject);
            msg.setText(body);
            sender.send(msg);
            log.info("[SMTP SENT] To={}, Subject={}", to, subject);
        } catch (Exception ex) {
            log.warn("[SMTP ERROR] Failed sending email to {}: {}", to, ex.getMessage());
        }
    }

    public void sendSms(String toPhoneOrEmail, String message) {
        if (!twilioEnabled || twilioSid.isBlank() || twilioToken.isBlank() || twilioFrom.isBlank()) {
            log.debug("[TWILIO DISABLED] To={}, Message={}", toPhoneOrEmail, message);
            return;
        }
        try {
            String auth = Base64.getEncoder()
                    .encodeToString((twilioSid + ":" + twilioToken).getBytes(StandardCharsets.UTF_8));
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("To", toPhoneOrEmail);
            form.add("From", twilioFrom);
            form.add("Body", message);

            RestClient.create()
                    .post()
                    .uri("https://api.twilio.com/2010-04-01/Accounts/{sid}/Messages.json", twilioSid)
                    .header("Authorization", "Basic " + auth)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toBodilessEntity();
            log.info("[TWILIO SMS SENT] To={}", toPhoneOrEmail);
        } catch (Exception ex) {
            log.warn("[TWILIO ERROR] Failed sending SMS to {}: {}", toPhoneOrEmail, ex.getMessage());
        }
    }
}
