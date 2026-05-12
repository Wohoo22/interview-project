package com.interview.flashsale.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data @Builder @NoArgsConstructor @AllArgsConstructor
public class FlashSaleItemResponse {
    private Long itemId;
    private Long productId;
    private String productName;
    private String productDescription;
    private BigDecimal basePrice;
    private BigDecimal salePrice;
    private int quantity;
    private int soldQuantity;
    private int remainingQuantity;
    private Long sessionId;
    private String sessionName;
    private LocalDateTime sessionStartTime;
    private LocalDateTime sessionEndTime;
}
