package com.interview.auth.infrastructure.notification;

import com.interview.auth.domain.Otp;
import com.interview.auth.domain.OtpSender;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Adapter (mock) — logs OTP instead of sending a real email/SMS.
 * Replace with EmailOtpSender or SmsOtpSender without touching any domain code.
 */
@Slf4j
@Component
public class LogOtpSender implements OtpSender {

    @Override
    public void send(String destination, Otp.OtpType type, String code) {
        log.info("[OTP] Sending {} OTP to {}: {}", type, destination, code);
    }
}
