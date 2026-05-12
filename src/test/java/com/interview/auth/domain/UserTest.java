package com.interview.auth.domain;

import com.interview.shared.exception.FlashSaleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.*;

@DisplayName("User Domain Tests")
class UserTest {

    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .id(1L)
                .email("test@example.com")
                .passwordHash("hashed")
                .balance(new BigDecimal("1000.00"))
                .build();
    }

    @Test
    @DisplayName("deductBalance: succeeds when balance is sufficient")
    void deductBalance_sufficient() {
        user.deductBalance(new BigDecimal("200.00"));
        assertThat(user.getBalance()).isEqualByComparingTo("800.00");
    }

    @Test
    @DisplayName("deductBalance: succeeds when exact balance")
    void deductBalance_exact() {
        user.deductBalance(new BigDecimal("1000.00"));
        assertThat(user.getBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("deductBalance: throws when balance is insufficient")
    void deductBalance_insufficient() {
        assertThatThrownBy(() -> user.deductBalance(new BigDecimal("1000.01")))
                .isInstanceOf(FlashSaleException.class)
                .hasMessageContaining("Insufficient balance");
    }

    @Test
    @DisplayName("markVerified: marks email as verified")
    void markVerified_email() {
        assertThat(user.isEmailVerified()).isFalse();
        user.markVerified(Otp.OtpType.EMAIL);
        assertThat(user.isEmailVerified()).isTrue();
        assertThat(user.isPhoneVerified()).isFalse();
    }

    @Test
    @DisplayName("markVerified: marks phone as verified")
    void markVerified_phone() {
        assertThat(user.isPhoneVerified()).isFalse();
        user.markVerified(Otp.OtpType.PHONE);
        assertThat(user.isPhoneVerified()).isTrue();
        assertThat(user.isEmailVerified()).isFalse();
    }

    @Test
    @DisplayName("isVerifiedFor: returns correct verification status for email")
    void isVerifiedFor_email() {
        assertThat(user.isVerifiedFor(Otp.OtpType.EMAIL)).isFalse();
        user.markVerified(Otp.OtpType.EMAIL);
        assertThat(user.isVerifiedFor(Otp.OtpType.EMAIL)).isTrue();
    }

    @Test
    @DisplayName("isVerifiedFor: returns correct verification status for phone")
    void isVerifiedFor_phone() {
        assertThat(user.isVerifiedFor(Otp.OtpType.PHONE)).isFalse();
        user.markVerified(Otp.OtpType.PHONE);
        assertThat(user.isVerifiedFor(Otp.OtpType.PHONE)).isTrue();
    }

    @Test
    @DisplayName("deductBalance: multiple deductions accumulate correctly")
    void deductBalance_multiple() {
        user.deductBalance(new BigDecimal("300.00"));
        user.deductBalance(new BigDecimal("200.00"));
        assertThat(user.getBalance()).isEqualByComparingTo("500.00");
    }
}
