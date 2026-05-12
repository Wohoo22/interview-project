package com.interview.inventory.domain;

import java.util.Optional;

/** Port — inventory persistence contract. */
public interface InventoryRepository {
    Optional<Inventory> findByProductId(Long productId);
    Inventory save(Inventory inventory);
}
