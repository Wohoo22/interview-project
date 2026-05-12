package com.interview.auth.application;

import com.interview.auth.api.dto.LoginRequest;
import com.interview.auth.api.dto.RegisterRequest;
import com.interview.auth.api.dto.VerifyOtpRequest;
import com.interview.auth.domain.*;
import com.interview.security.JwtTokenProvider;
import com.interview.shared.exception.BadRequestException;
import com.interview.shared.exception.ConflictException;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Date;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthApplicationService Tests")
class AuthApplicationServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private OtpDomainService otpDomainService;
    @Mock private JwtTokenProvider jwtTokenProvider;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOps;

    @InjectMocks
    private AuthApplicationService authService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "accessTokenExpiryMs", 900000L);
    }

    // ── register ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("register: succeeds with valid email")
    void register_email_success() {
        RegisterRequest req = new RegisterRequest();
        req.setEmail("user@example.com");
        req.setPassword("password123");

        when(userRepository.existsByEmail("user@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("hashed");
        User saved = User.builder().id(1L).email("user@example.com").passwordHash("hashed").build();
        when(userRepository.save(any())).thenReturn(saved);

        String result = authService.register(req);

        assertThat(result).contains("email");
        verify(otpDomainService).generateAndSend(saved, Otp.OtpType.EMAIL);
    }

    @Test
    @DisplayName("register: succeeds with valid phone")
    void register_phone_success() {
        RegisterRequest req = new RegisterRequest();
        req.setPhone("+84912345678");
        req.setPassword("password123");

        when(userRepository.existsByPhone("+84912345678")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("hashed");
        User saved = User.builder().id(2L).phone("+84912345678").passwordHash("hashed").build();
        when(userRepository.save(any())).thenReturn(saved);

        String result = authService.register(req);

        assertThat(result).contains("phone");
        verify(otpDomainService).generateAndSend(saved, Otp.OtpType.PHONE);
    }

    @Test
    @DisplayName("register: throws ConflictException when email already registered")
    void register_emailConflict() {
        RegisterRequest req = new RegisterRequest();
        req.setEmail("existing@example.com");
        req.setPassword("password123");

        when(userRepository.existsByEmail("existing@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Email already registered");
    }

    @Test
    @DisplayName("register: throws ConflictException when phone already registered")
    void register_phoneConflict() {
        RegisterRequest req = new RegisterRequest();
        req.setPhone("+84912345678");
        req.setPassword("password123");

        when(userRepository.existsByPhone("+84912345678")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Phone number already registered");
    }

    @Test
    @DisplayName("register: throws BadRequestException for invalid identifier")
    void register_invalidIdentifier() {
        RegisterRequest req = new RegisterRequest();
        req.setEmail("not-valid");
        req.setPhone("abc");
        req.setPassword("password123");

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("valid email or phone");
    }

    // ── login ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("login: succeeds with verified email")
    void login_email_success() {
        LoginRequest req = new LoginRequest();
        req.setIdentifier("user@example.com");
        req.setPassword("password123");

        User user = User.builder()
                .id(1L).email("user@example.com").passwordHash("hashed")
                .emailVerified(true).build();

        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hashed")).thenReturn(true);
        when(jwtTokenProvider.generateAccessToken(1L, "user@example.com")).thenReturn("access-token");
        when(jwtTokenProvider.generateRefreshToken(1L, "user@example.com")).thenReturn("refresh-token");

        var response = authService.login(req);

        assertThat(response.getAccessToken()).isEqualTo("access-token");
        assertThat(response.getRefreshToken()).isEqualTo("refresh-token");
        assertThat(response.getTokenType()).isEqualTo("Bearer");
    }

    @Test
    @DisplayName("login: throws BadRequestException for wrong password")
    void login_wrongPassword() {
        LoginRequest req = new LoginRequest();
        req.setIdentifier("user@example.com");
        req.setPassword("wrong");

        User user = User.builder()
                .id(1L).email("user@example.com").passwordHash("hashed")
                .emailVerified(true).build();

        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid credentials");
    }

    @Test
    @DisplayName("login: throws BadRequestException when email not verified")
    void login_emailNotVerified() {
        LoginRequest req = new LoginRequest();
        req.setIdentifier("user@example.com");
        req.setPassword("password123");

        User user = User.builder()
                .id(1L).email("user@example.com").passwordHash("hashed")
                .emailVerified(false).build();

        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password123", "hashed")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("not verified");
    }

    @Test
    @DisplayName("login: throws BadRequestException when user not found")
    void login_userNotFound() {
        LoginRequest req = new LoginRequest();
        req.setIdentifier("unknown@example.com");
        req.setPassword("password123");

        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid credentials");
    }

    // ── logout ────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("logout: blacklists valid token in Redis")
    void logout_blacklistsToken() {
        String token = "valid-jwt-token";
        Claims claims = mock(Claims.class);
        when(claims.getExpiration()).thenReturn(new Date(System.currentTimeMillis() + 60_000));

        when(jwtTokenProvider.validateToken(token)).thenReturn(true);
        when(jwtTokenProvider.parseToken(token)).thenReturn(claims);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);

        authService.logout(token);

        verify(valueOps).set(eq("blacklist:" + token), eq("1"), anyLong(), any());
    }

    @Test
    @DisplayName("logout: ignores invalid token silently")
    void logout_invalidToken() {
        String token = "invalid-token";
        when(jwtTokenProvider.validateToken(token)).thenReturn(false);

        assertThatCode(() -> authService.logout(token)).doesNotThrowAnyException();
        verifyNoInteractions(redisTemplate);
    }

    // ── verifyOtp ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("verifyOtp: marks email verified and returns success message")
    void verifyOtp_email_success() {
        VerifyOtpRequest req = new VerifyOtpRequest();
        req.setIdentifier("user@example.com");
        req.setOtpCode("123456");

        User user = User.builder()
                .id(1L).email("user@example.com").passwordHash("hashed").build();

        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        doNothing().when(otpDomainService).verify(any(), any(), any());
        when(userRepository.save(any())).thenReturn(user);

        String result = authService.verifyOtp(req);

        assertThat(result).contains("Email").contains("verified");
        assertThat(user.isEmailVerified()).isTrue();
        verify(userRepository).save(user);
    }

    @Test
    @DisplayName("verifyOtp: throws BadRequestException when user not found")
    void verifyOtp_userNotFound() {
        VerifyOtpRequest req = new VerifyOtpRequest();
        req.setIdentifier("unknown@example.com");
        req.setOtpCode("123456");

        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.verifyOtp(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("User not found");
    }
}
