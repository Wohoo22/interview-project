package com.interview.inventory.domain;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * Inventory aggregate — tracks physical stock per product.
 * Uses productId (Long) instead of a JPA @OneToOne to Product to respect
 * bounded context isolation: the inventory context doesn't own the catalog model.
 */
@Entity
@Table(name = "inventory")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Inventory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false, unique = true)
    private Long productId;

    @Column(nullable = false)
    @Builder.Default
    private int quantity = 0;

    @Column(name = "last_sync_at", nullable = false)
    private LocalDateTime lastSyncAt;

    @PrePersist
    @PreUpdate
    protected void onSync() {
        lastSyncAt = LocalDateTime.now();
    }

    // ── Domain behaviour ──────────────────────────────────────────────────────

    public void decrement(int delta) {
        if (this.quantity < delta) {
            throw new IllegalStateException("Cannot decrement inventory below zero for productId=" + productId);
        }
        this.quantity -= delta;
    }
}
