package com.interview.auth.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.*;

@DisplayName("Otp Domain Tests")
class OtpTest {

    private Otp buildOtp(LocalDateTime expiresAt, boolean used) {
        return Otp.builder()
                .id(1L)
                .otpCode("123456")
                .otpType(Otp.OtpType.EMAIL)
                .expiresAt(expiresAt)
                .used(used)
                .build();
    }

    @Test
    @DisplayName("isExpired: returns false when OTP is still valid")
    void isExpired_notExpired() {
        Otp otp = buildOtp(LocalDateTime.now().plusMinutes(5), false);
        assertThat(otp.isExpired()).isFalse();
    }

    @Test
    @DisplayName("isExpired: returns true when OTP has expired")
    void isExpired_expired() {
        Otp otp = buildOtp(LocalDateTime.now().minusSeconds(1), false);
        assertThat(otp.isExpired()).isTrue();
    }

    @Test
    @DisplayName("matches: returns true for correct code")
    void matches_correct() {
        Otp otp = buildOtp(LocalDateTime.now().plusMinutes(5), false);
        assertThat(otp.matches("123456")).isTrue();
    }

    @Test
    @DisplayName("matches: returns false for wrong code")
    void matches_wrong() {
        Otp otp = buildOtp(LocalDateTime.now().plusMinutes(5), false);
        assertThat(otp.matches("999999")).isFalse();
    }

    @Test
    @DisplayName("consume: marks OTP as used")
    void consume() {
        Otp otp = buildOtp(LocalDateTime.now().plusMinutes(5), false);
        assertThat(otp.isUsed()).isFalse();
        otp.consume();
        assertThat(otp.isUsed()).isTrue();
    }

    @Test
    @DisplayName("OtpType: EMAIL and PHONE enum values exist")
    void otpType_enumValues() {
        assertThat(Otp.OtpType.values()).containsExactlyInAnyOrder(
                Otp.OtpType.EMAIL, Otp.OtpType.PHONE);
    }
}
