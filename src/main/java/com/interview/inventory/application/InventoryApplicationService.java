package com.interview.inventory.application;

import com.interview.inventory.domain.Inventory;
import com.interview.inventory.domain.InventoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Application Service — inventory use cases.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryApplicationService {

    private final InventoryRepository inventoryRepository;

    @Transactional(readOnly = true)
    public Optional<Inventory> getInventory(Long productId) {
        return inventoryRepository.findByProductId(productId);
    }

    @Transactional
    public void decrementInventory(Long productId, int delta) {
        Inventory inventory = inventoryRepository.findByProductId(productId)
                .orElseGet(() -> {
                    log.warn("Inventory record not found for productId={}; creating with 0", productId);
                    return Inventory.builder().productId(productId).quantity(0).build();
                });
        inventory.decrement(delta);
        inventoryRepository.save(inventory);
    }
}
