package com.interview.inventory.infrastructure.persistence;

import com.interview.inventory.domain.Inventory;
import com.interview.inventory.domain.InventoryRepository;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JpaInventoryRepository extends JpaRepository<Inventory, Long>, InventoryRepository {
}
