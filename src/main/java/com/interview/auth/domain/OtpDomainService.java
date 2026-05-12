package com.interview.auth.domain;

import com.interview.shared.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;

/**
 * Domain Service — encapsulates OTP generation and verification logic.
 * Depends only on domain ports; no infrastructure details leak in.
 */
@Service
@RequiredArgsConstructor
public class OtpDomainService {

    private final OtpRepository otpRepository;
    private final OtpSender otpSender;

    @Value("${app.otp.expiry-minutes:5}")
    private int expiryMinutes;

    @Value("${app.otp.length:6}")
    private int otpLength;

    private final SecureRandom secureRandom = new SecureRandom();

    @Transactional
    public void generateAndSend(User user, Otp.OtpType type) {
        otpRepository.invalidatePreviousOtps(user.getId(), type);

        String code = generateCode();
        Otp otp = Otp.builder()
                .user(user)
                .otpCode(code)
                .otpType(type)
                .expiresAt(LocalDateTime.now().plusMinutes(expiryMinutes))
                .used(false)
                .build();
        otpRepository.save(otp);

        String destination = (type == Otp.OtpType.EMAIL) ? user.getEmail() : user.getPhone();
        otpSender.send(destination, type, code);
    }

    @Transactional
    public void verify(User user, Otp.OtpType type, String code) {
        Otp otp = otpRepository.findLatestValidOtp(user.getId(), type, LocalDateTime.now())
                .orElseThrow(() -> new BadRequestException("No valid OTP found. Please request a new one."));

        if (!otp.matches(code)) {
            throw new BadRequestException("Invalid OTP code");
        }

        otp.consume();
        otpRepository.save(otp);
    }

    private String generateCode() {
        int max = (int) Math.pow(10, otpLength);
        int code = secureRandom.nextInt(max);
        return String.format("%0" + otpLength + "d", code);
    }
}
