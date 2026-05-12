package com.interview.flashsale.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.config.SecurityConfig;
import com.interview.flashsale.api.dto.FlashSaleItemResponse;
import com.interview.flashsale.api.dto.PurchaseRequest;
import com.interview.flashsale.api.dto.PurchaseResponse;
import com.interview.flashsale.application.FlashSaleApplicationService;
import com.interview.security.JwtTokenProvider;
import com.interview.security.UserDetailsServiceImpl;
import com.interview.shared.exception.FlashSaleException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(FlashSaleController.class)
@Import(SecurityConfig.class)
@DisplayName("FlashSaleController Web Layer Tests")
class FlashSaleControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;

    @MockBean FlashSaleApplicationService flashSaleService;
    @MockBean JwtTokenProvider jwtTokenProvider;
    @MockBean UserDetailsServiceImpl userDetailsService;
    @MockBean StringRedisTemplate redisTemplate;

    // ── GET /api/v1/flash-sale/current ────────────────────────────────────────

    @Test
    @DisplayName("getCurrentItems: 200 OK with item list (public endpoint)")
    @WithMockUser
    void getCurrentItems_returnsItems() throws Exception {
        FlashSaleItemResponse item = FlashSaleItemResponse.builder()
                .itemId(1L).productId(10L).productName("Flash Product")
                .salePrice(new BigDecimal("299.00"))
                .quantity(100).soldQuantity(30).remainingQuantity(70)
                .sessionId(1L).sessionName("Morning Sale")
                .sessionStartTime(LocalDateTime.now().minusMinutes(30))
                .sessionEndTime(LocalDateTime.now().plusMinutes(30))
                .build();

        when(flashSaleService.getCurrentItems()).thenReturn(List.of(item));

        mockMvc.perform(get("/api/v1/flash-sale/current"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[0].itemId").value(1))
                .andExpect(jsonPath("$.data[0].productName").value("Flash Product"))
                .andExpect(jsonPath("$.data[0].remainingQuantity").value(70));
    }

    @Test
    @DisplayName("getCurrentItems: 200 OK with empty list when no active session")
    @WithMockUser
    void getCurrentItems_emptyList() throws Exception {
        when(flashSaleService.getCurrentItems()).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/flash-sale/current"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    @DisplayName("getCurrentItems: 403 Forbidden without authentication (Spring Security 6 default)")
    void getCurrentItems_unauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/flash-sale/current"))
                .andExpect(status().isForbidden());
    }

    // ── POST /api/v1/flash-sale/purchase ─────────────────────────────────────

    @Test
    @DisplayName("purchase: 201 Created on successful purchase")
    @WithMockUser(username = "1")
    void purchase_success() throws Exception {
        PurchaseRequest req = new PurchaseRequest();
        req.setFlashSaleItemId(100L);

        PurchaseResponse response = PurchaseResponse.builder()
                .orderId(1L).amount(new BigDecimal("299.00"))
                .status("COMPLETED").idempotencyKey("1:100:2024-01-01")
                .createdAt(LocalDateTime.now())
                .build();

        when(flashSaleService.purchase(1L, 100L)).thenReturn(response);

        mockMvc.perform(post("/api/v1/flash-sale/purchase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.orderId").value(1))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }

    @Test
    @DisplayName("purchase: 403 Forbidden without authentication (Spring Security 6 default)")
    void purchase_unauthorized() throws Exception {
        PurchaseRequest req = new PurchaseRequest();
        req.setFlashSaleItemId(100L);

        mockMvc.perform(post("/api/v1/flash-sale/purchase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("purchase: 400 Bad Request when flashSaleItemId is null")
    @WithMockUser(username = "1")
    void purchase_missingItemId() throws Exception {
        PurchaseRequest req = new PurchaseRequest();
        // flashSaleItemId is null

        mockMvc.perform(post("/api/v1/flash-sale/purchase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("purchase: 400 Bad Request when flashSaleItemId is negative")
    @WithMockUser(username = "1")
    void purchase_negativeItemId() throws Exception {
        PurchaseRequest req = new PurchaseRequest();
        req.setFlashSaleItemId(-1L);

        mockMvc.perform(post("/api/v1/flash-sale/purchase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("purchase: 422 Unprocessable Entity when user already purchased today")
    @WithMockUser(username = "1")
    void purchase_alreadyPurchasedToday() throws Exception {
        PurchaseRequest req = new PurchaseRequest();
        req.setFlashSaleItemId(100L);

        when(flashSaleService.purchase(anyLong(), anyLong()))
                .thenThrow(new FlashSaleException("You have already made a flash sale purchase today"));

        mockMvc.perform(post("/api/v1/flash-sale/purchase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("already made a flash sale purchase today")));
    }

    @Test
    @DisplayName("purchase: 422 Unprocessable Entity when item is sold out")
    @WithMockUser(username = "1")
    void purchase_soldOut() throws Exception {
        PurchaseRequest req = new PurchaseRequest();
        req.setFlashSaleItemId(100L);

        when(flashSaleService.purchase(anyLong(), anyLong()))
                .thenThrow(new FlashSaleException("Sorry, this item is sold out"));

        mockMvc.perform(post("/api/v1/flash-sale/purchase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Sorry, this item is sold out"));
    }

    @Test
    @DisplayName("purchase: 422 Unprocessable Entity when session is not active")
    @WithMockUser(username = "1")
    void purchase_sessionNotActive() throws Exception {
        PurchaseRequest req = new PurchaseRequest();
        req.setFlashSaleItemId(100L);

        when(flashSaleService.purchase(anyLong(), anyLong()))
                .thenThrow(new FlashSaleException("This item is not available in an active flash sale session"));

        mockMvc.perform(post("/api/v1/flash-sale/purchase")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.containsString("not available in an active flash sale session")));
    }
}
