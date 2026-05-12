package com.interview.flashsale.domain;

import com.interview.catalog.domain.Product;
import com.interview.shared.exception.FlashSaleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.*;

@DisplayName("FlashSaleItem Domain Tests")
class FlashSaleItemTest {

    private FlashSaleSession activeSession;
    private FlashSaleSession inactiveSession;
    private Product product;

    @BeforeEach
    void setUp() {
        activeSession = FlashSaleSession.builder()
                .id(1L)
                .name("Active Session")
                .startTime(LocalDateTime.now().minusMinutes(30))
                .endTime(LocalDateTime.now().plusMinutes(30))
                .status(FlashSaleSession.SessionStatus.ACTIVE)
                .build();

        inactiveSession = FlashSaleSession.builder()
                .id(2L)
                .name("Future Session")
                .startTime(LocalDateTime.now().plusHours(1))
                .endTime(LocalDateTime.now().plusHours(2))
                .status(FlashSaleSession.SessionStatus.ACTIVE)
                .build();

        product = Product.builder()
                .id(1L)
                .name("Test Product")
                .basePrice(new BigDecimal("500.00"))
                .build();
    }

    @Test
    @DisplayName("getRemainingQuantity: calculates correctly")
    void getRemainingQuantity() {
        FlashSaleItem item = FlashSaleItem.builder()
                .session(activeSession).product(product)
                .quantity(100).soldQuantity(30)
                .salePrice(new BigDecimal("299.00"))
                .build();

        assertThat(item.getRemainingQuantity()).isEqualTo(70);
    }

    @Test
    @DisplayName("getRemainingQuantity: returns 0 when fully sold")
    void getRemainingQuantity_zero() {
        FlashSaleItem item = FlashSaleItem.builder()
                .session(activeSession).product(product)
                .quantity(50).soldQuantity(50)
                .salePrice(new BigDecimal("299.00"))
                .build();

        assertThat(item.getRemainingQuantity()).isZero();
    }

    @Test
    @DisplayName("validatePurchasable: passes for in-stock item in active session")
    void validatePurchasable_success() {
        FlashSaleItem item = FlashSaleItem.builder()
                .session(activeSession).product(product)
                .quantity(10).soldQuantity(5)
                .salePrice(new BigDecimal("299.00"))
                .build();

        assertThatCode(() -> item.validatePurchasable(LocalDateTime.now()))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("validatePurchasable: throws when session is not currently active")
    void validatePurchasable_sessionNotActive() {
        FlashSaleItem item = FlashSaleItem.builder()
                .session(inactiveSession).product(product)
                .quantity(10).soldQuantity(0)
                .salePrice(new BigDecimal("299.00"))
                .build();

        assertThatThrownBy(() -> item.validatePurchasable(LocalDateTime.now()))
                .isInstanceOf(FlashSaleException.class)
                .hasMessageContaining("not available in an active flash sale session");
    }

    @Test
    @DisplayName("validatePurchasable: throws when item is sold out")
    void validatePurchasable_soldOut() {
        FlashSaleItem item = FlashSaleItem.builder()
                .session(activeSession).product(product)
                .quantity(10).soldQuantity(10)
                .salePrice(new BigDecimal("299.00"))
                .build();

        assertThatThrownBy(() -> item.validatePurchasable(LocalDateTime.now()))
                .isInstanceOf(FlashSaleException.class)
                .hasMessageContaining("sold out");
    }

    @Test
    @DisplayName("validatePurchasable: throws for inactive session status even within time window")
    void validatePurchasable_inactiveStatus() {
        FlashSaleSession closedSession = FlashSaleSession.builder()
                .id(3L).name("Closed")
                .startTime(LocalDateTime.now().minusMinutes(10))
                .endTime(LocalDateTime.now().plusMinutes(10))
                .status(FlashSaleSession.SessionStatus.INACTIVE)
                .build();

        FlashSaleItem item = FlashSaleItem.builder()
                .session(closedSession).product(product)
                .quantity(10).soldQuantity(0)
                .salePrice(new BigDecimal("299.00"))
                .build();

        assertThatThrownBy(() -> item.validatePurchasable(LocalDateTime.now()))
                .isInstanceOf(FlashSaleException.class);
    }
}
