package com.interview.flashsale.domain;

import com.interview.catalog.domain.Product;
import com.interview.shared.exception.FlashSaleException;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Aggregate Root of the flash sale purchase flow.
 * Business rules about stock availability and session windows live here.
 */
@Entity
@Table(name = "flash_sale_items")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class FlashSaleItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "session_id", nullable = false)
    private FlashSaleSession session;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "sold_quantity", nullable = false)
    @Builder.Default
    private int soldQuantity = 0;

    @Column(name = "sale_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal salePrice;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    // ── Domain behaviour ──────────────────────────────────────────────────────

    public int getRemainingQuantity() {
        return quantity - soldQuantity;
    }

    /**
     * Validates that this item can be purchased right now.
     * Throws {@link FlashSaleException} with the reason if it cannot.
     */
    public void validatePurchasable(LocalDateTime now) {
        if (!session.isCurrentlyActive(now)) {
            throw new FlashSaleException("This item is not available in an active flash sale session");
        }
        if (getRemainingQuantity() <= 0) {
            throw new FlashSaleException("Sorry, this item is sold out");
        }
    }
}
