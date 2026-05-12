package com.interview.auth.domain;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Port (outbound) — OTP persistence contract.
 */
public interface OtpRepository {
    Optional<Otp> findLatestValidOtp(Long userId, Otp.OtpType type, LocalDateTime now);
    void invalidatePreviousOtps(Long userId, Otp.OtpType type);
    Otp save(Otp otp);
}
