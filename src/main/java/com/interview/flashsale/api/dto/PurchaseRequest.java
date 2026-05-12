package com.interview.flashsale.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class PurchaseRequest {

    @NotNull(message = "Flash sale item ID is required")
    @Positive(message = "Flash sale item ID must be positive")
    private Long flashSaleItemId;
}
