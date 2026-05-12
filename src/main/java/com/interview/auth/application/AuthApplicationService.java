package com.interview.auth.application;

import com.interview.auth.api.dto.AuthResponse;
import com.interview.auth.api.dto.LoginRequest;
import com.interview.auth.api.dto.RegisterRequest;
import com.interview.auth.api.dto.VerifyOtpRequest;
import com.interview.auth.domain.Otp;
import com.interview.auth.domain.OtpDomainService;
import com.interview.auth.domain.User;
import com.interview.auth.domain.UserRepository;
import com.interview.security.JwtTokenProvider;
import com.interview.shared.exception.BadRequestException;
import com.interview.shared.exception.ConflictException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Application Service — thin orchestrator for auth use cases.
 * Contains NO business logic; delegates to domain objects and domain services.
 */
@Service
@RequiredArgsConstructor
public class AuthApplicationService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("^\\+?[0-9]{8,15}$");

    private final UserRepository userRepository;
    private final OtpDomainService otpDomainService;
    private final JwtTokenProvider jwtTokenProvider;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redisTemplate;

    @Value("${app.jwt.access-token-expiry-ms}")
    private long accessTokenExpiryMs;

    @Transactional
    public String register(RegisterRequest request) {
        boolean isEmail = isEmail(request.getEmail());
        boolean isPhone = isPhone(request.getPhone());

        if (!isEmail && !isPhone) {
            throw new BadRequestException("Provide a valid email or phone number");
        }
        if (isEmail && userRepository.existsByEmail(request.getEmail())) {
            throw new ConflictException("Email already registered");
        }
        if (isPhone && userRepository.existsByPhone(request.getPhone())) {
            throw new ConflictException("Phone number already registered");
        }

        User user = User.builder()
                .email(isEmail ? request.getEmail() : null)
                .phone(isPhone ? request.getPhone() : null)
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .build();
        user = userRepository.save(user);

        Otp.OtpType otpType = isEmail ? Otp.OtpType.EMAIL : Otp.OtpType.PHONE;
        otpDomainService.generateAndSend(user, otpType);

        return "Registration successful. Please verify your " + (isEmail ? "email" : "phone") + ".";
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = resolveUser(request.getIdentifier());
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Invalid credentials");
        }

        Otp.OtpType otpType = isEmail(request.getIdentifier()) ? Otp.OtpType.EMAIL : Otp.OtpType.PHONE;
        if (!user.isVerifiedFor(otpType)) {
            throw new BadRequestException((otpType == Otp.OtpType.EMAIL ? "Email" : "Phone")
                    + " not verified. Please verify first.");
        }

        String accessToken = jwtTokenProvider.generateAccessToken(user.getId(), request.getIdentifier());
        String refreshToken = jwtTokenProvider.generateRefreshToken(user.getId(), request.getIdentifier());
        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(accessTokenExpiryMs / 1000)
                .build();
    }

    public void logout(String token) {
        if (jwtTokenProvider.validateToken(token)) {
            long remainingMs = jwtTokenProvider.parseToken(token).getExpiration().getTime()
                    - System.currentTimeMillis();
            if (remainingMs > 0) {
                redisTemplate.opsForValue().set("blacklist:" + token, "1", remainingMs, TimeUnit.MILLISECONDS);
            }
        }
    }

    @Transactional
    public String verifyOtp(VerifyOtpRequest request) {
        User user = resolveUser(request.getIdentifier());
        if (user == null) {
            throw new BadRequestException("User not found");
        }

        Otp.OtpType otpType = isEmail(request.getIdentifier()) ? Otp.OtpType.EMAIL : Otp.OtpType.PHONE;
        otpDomainService.verify(user, otpType, request.getOtpCode());

        user.markVerified(otpType);
        userRepository.save(user);

        return (otpType == Otp.OtpType.EMAIL ? "Email" : "Phone") + " verified successfully";
    }

    private User resolveUser(String identifier) {
        if (isEmail(identifier)) {
            return userRepository.findByEmail(identifier).orElse(null);
        } else if (isPhone(identifier)) {
            return userRepository.findByPhone(identifier).orElse(null);
        }
        throw new BadRequestException("Invalid identifier format");
    }

    private boolean isEmail(String value) {
        return value != null && EMAIL_PATTERN.matcher(value).matches();
    }

    private boolean isPhone(String value) {
        return value != null && PHONE_PATTERN.matcher(value).matches();
    }
}
