package com.interview.flashsale.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class PurchaseResponse {
    private Long orderId;
    private String idempotencyKey;
    private BigDecimal amount;
    private String status;
    private LocalDateTime createdAt;
}
