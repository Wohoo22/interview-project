package com.interview.auth.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.auth.api.dto.AuthResponse;
import com.interview.auth.api.dto.LoginRequest;
import com.interview.auth.api.dto.RegisterRequest;
import com.interview.auth.api.dto.VerifyOtpRequest;
import com.interview.auth.application.AuthApplicationService;
import com.interview.config.SecurityConfig;
import com.interview.security.JwtAuthenticationFilter;
import com.interview.security.JwtTokenProvider;
import com.interview.security.UserDetailsServiceImpl;
import com.interview.shared.exception.BadRequestException;
import com.interview.shared.exception.ConflictException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
@DisplayName("AuthController Web Layer Tests")
class AuthControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    @MockBean AuthApplicationService authService;
    @MockBean JwtTokenProvider jwtTokenProvider;
    @MockBean UserDetailsServiceImpl userDetailsService;
    @MockBean StringRedisTemplate redisTemplate;

    // ── POST /api/v1/auth/register ────────────────────────────────────────────

    @Test
    @DisplayName("register: 201 Created on successful email registration")
    void register_emailSuccess() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setEmail("newuser@example.com");
        req.setPassword("password123");

        when(authService.register(any())).thenReturn("Registration successful. Please verify your email.");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.containsString("email")));
    }

    @Test
    @DisplayName("register: 201 Created on successful phone registration")
    void register_phoneSuccess() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setPhone("+84912345678");
        req.setPassword("password123");

        when(authService.register(any())).thenReturn("Registration successful. Please verify your phone.");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("register: 400 Bad Request when password is missing")
    void register_missingPassword() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setEmail("user@example.com");
        // no password

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("register: 409 Conflict when email already registered")
    void register_emailConflict() throws Exception {
        RegisterRequest req = new RegisterRequest();
        req.setEmail("existing@example.com");
        req.setPassword("password123");

        when(authService.register(any())).thenThrow(new ConflictException("Email already registered"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Email already registered"));
    }

    // ── POST /api/v1/auth/login ───────────────────────────────────────────────

    @Test
    @DisplayName("login: 200 OK with token response on success")
    void login_success() throws Exception {
        LoginRequest req = new LoginRequest();
        req.setIdentifier("user@example.com");
        req.setPassword("password123");

        AuthResponse authResponse = AuthResponse.builder()
                .accessToken("access-jwt").refreshToken("refresh-jwt")
                .tokenType("Bearer").expiresIn(900L).build();

        when(authService.login(any())).thenReturn(authResponse);

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("access-jwt"))
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"));
    }

    @Test
    @DisplayName("login: 400 Bad Request for invalid credentials")
    void login_invalidCredentials() throws Exception {
        LoginRequest req = new LoginRequest();
        req.setIdentifier("user@example.com");
        req.setPassword("wrong");

        when(authService.login(any())).thenThrow(new BadRequestException("Invalid credentials"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid credentials"));
    }

    @Test
    @DisplayName("login: 400 Bad Request when identifier is blank")
    void login_blankIdentifier() throws Exception {
        LoginRequest req = new LoginRequest();
        req.setIdentifier("");
        req.setPassword("password123");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    // ── POST /api/v1/auth/logout ──────────────────────────────────────────────

    @Test
    @DisplayName("logout: 403 Forbidden when no token provided (Spring Security 6 default for anonymous)")
    void logout_noToken() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("logout: 200 OK with valid token")
    void logout_withValidToken() throws Exception {
        String token = "valid-jwt-token";
        when(jwtTokenProvider.validateToken(token)).thenReturn(true);
        when(jwtTokenProvider.getUserIdFromToken(token)).thenReturn(1L);
        when(redisTemplate.hasKey("blacklist:" + token)).thenReturn(false);

        var userDetails = org.springframework.security.core.userdetails.User
                .withUsername("1").password("x").roles("USER").build();
        when(userDetailsService.loadUserByUsername("1")).thenReturn(userDetails);
        doNothing().when(authService).logout(token);

        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    // ── POST /api/v1/auth/verify-otp ─────────────────────────────────────────

    @Test
    @DisplayName("verify-otp: 200 OK on successful verification")
    void verifyOtp_success() throws Exception {
        VerifyOtpRequest req = new VerifyOtpRequest();
        req.setIdentifier("user@example.com");
        req.setOtpCode("123456");

        when(authService.verifyOtp(any())).thenReturn("Email verified successfully");

        mockMvc.perform(post("/api/v1/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value("Email verified successfully"));
    }

    @Test
    @DisplayName("verify-otp: 400 Bad Request for invalid OTP code")
    void verifyOtp_invalidCode() throws Exception {
        VerifyOtpRequest req = new VerifyOtpRequest();
        req.setIdentifier("user@example.com");
        req.setOtpCode("000000");

        when(authService.verifyOtp(any())).thenThrow(new BadRequestException("Invalid OTP code"));

        mockMvc.perform(post("/api/v1/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid OTP code"));
    }

    @Test
    @DisplayName("verify-otp: 400 Bad Request when fields are blank")
    void verifyOtp_blankFields() throws Exception {
        VerifyOtpRequest req = new VerifyOtpRequest();
        req.setIdentifier("");
        req.setOtpCode("");

        mockMvc.perform(post("/api/v1/auth/verify-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }
}
