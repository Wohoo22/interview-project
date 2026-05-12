package com.interview.auth.domain;

/**
 * Port (outbound) — OTP delivery contract.
 *
 * Open/Closed principle: the domain is closed for modification but open for
 * extension — swap LogOtpSender for EmailOtpSender or SmsOtpSender without
 * changing any domain or application code.
 */
public interface OtpSender {
    void send(String destination, Otp.OtpType type, String code);
}
