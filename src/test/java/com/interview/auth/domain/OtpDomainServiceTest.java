package com.interview.auth.domain;

import com.interview.shared.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("OtpDomainService Tests")
class OtpDomainServiceTest {

    @Mock
    private OtpRepository otpRepository;

    @Mock
    private OtpSender otpSender;

    @InjectMocks
    private OtpDomainService otpDomainService;

    private User user;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(otpDomainService, "expiryMinutes", 5);
        ReflectionTestUtils.setField(otpDomainService, "otpLength", 6);

        user = User.builder()
                .id(1L)
                .email("test@example.com")
                .phone("+84912345678")
                .build();
    }

    @Test
    @DisplayName("generateAndSend: invalidates previous OTPs, saves new one, and sends it for EMAIL")
    void generateAndSend_email() {
        when(otpRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        otpDomainService.generateAndSend(user, Otp.OtpType.EMAIL);

        verify(otpRepository).invalidatePreviousOtps(user.getId(), Otp.OtpType.EMAIL);
        verify(otpRepository).save(argThat(otp ->
                otp.getOtpType() == Otp.OtpType.EMAIL
                && otp.getOtpCode().length() == 6
                && !otp.isUsed()
                && otp.getExpiresAt().isAfter(LocalDateTime.now())
        ));
        verify(otpSender).send(eq(user.getEmail()), eq(Otp.OtpType.EMAIL), anyString());
    }

    @Test
    @DisplayName("generateAndSend: sends to phone number for PHONE type")
    void generateAndSend_phone() {
        when(otpRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        otpDomainService.generateAndSend(user, Otp.OtpType.PHONE);

        verify(otpSender).send(eq(user.getPhone()), eq(Otp.OtpType.PHONE), anyString());
    }

    @Test
    @DisplayName("verify: succeeds when OTP matches and is not expired")
    void verify_success() {
        Otp validOtp = Otp.builder()
                .id(1L)
                .user(user)
                .otpCode("123456")
                .otpType(Otp.OtpType.EMAIL)
                .expiresAt(LocalDateTime.now().plusMinutes(5))
                .used(false)
                .build();

        when(otpRepository.findLatestValidOtp(eq(user.getId()), eq(Otp.OtpType.EMAIL), any()))
                .thenReturn(Optional.of(validOtp));
        when(otpRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        otpDomainService.verify(user, Otp.OtpType.EMAIL, "123456");

        assertThat(validOtp.isUsed()).isTrue();
        verify(otpRepository).save(validOtp);
    }

    @Test
    @DisplayName("verify: throws BadRequestException when no valid OTP found")
    void verify_noValidOtp() {
        when(otpRepository.findLatestValidOtp(any(), any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> otpDomainService.verify(user, Otp.OtpType.EMAIL, "123456"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("No valid OTP found");
    }

    @Test
    @DisplayName("verify: throws BadRequestException when OTP code does not match")
    void verify_wrongCode() {
        Otp validOtp = Otp.builder()
                .id(1L)
                .user(user)
                .otpCode("123456")
                .otpType(Otp.OtpType.EMAIL)
                .expiresAt(LocalDateTime.now().plusMinutes(5))
                .used(false)
                .build();

        when(otpRepository.findLatestValidOtp(any(), any(), any())).thenReturn(Optional.of(validOtp));

        assertThatThrownBy(() -> otpDomainService.verify(user, Otp.OtpType.EMAIL, "999999"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid OTP code");
    }
}
