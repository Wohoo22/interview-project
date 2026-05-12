package com.interview.inventory.application;

import com.interview.inventory.domain.Inventory;
import com.interview.inventory.domain.InventoryRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("InventoryApplicationService Tests")
class InventoryApplicationServiceTest {

    @Mock private InventoryRepository inventoryRepository;

    @InjectMocks
    private InventoryApplicationService inventoryService;

    @Test
    @DisplayName("getInventory: returns inventory when found")
    void getInventory_found() {
        Inventory inv = Inventory.builder().id(1L).productId(10L).quantity(200).build();
        when(inventoryRepository.findByProductId(10L)).thenReturn(Optional.of(inv));

        Optional<Inventory> result = inventoryService.getInventory(10L);

        assertThat(result).isPresent();
        assertThat(result.get().getQuantity()).isEqualTo(200);
    }

    @Test
    @DisplayName("getInventory: returns empty when not found")
    void getInventory_notFound() {
        when(inventoryRepository.findByProductId(99L)).thenReturn(Optional.empty());

        Optional<Inventory> result = inventoryService.getInventory(99L);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("decrementInventory: decrements existing inventory record")
    void decrementInventory_existing() {
        Inventory inv = Inventory.builder().id(1L).productId(10L).quantity(100).build();
        when(inventoryRepository.findByProductId(10L)).thenReturn(Optional.of(inv));
        when(inventoryRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        inventoryService.decrementInventory(10L, 5);

        assertThat(inv.getQuantity()).isEqualTo(95);
        verify(inventoryRepository).save(inv);
    }

    @Test
    @DisplayName("decrementInventory: creates new inventory record when not found and then decrements")
    void decrementInventory_createWhenNotFound() {
        when(inventoryRepository.findByProductId(99L)).thenReturn(Optional.empty());
        // Inventory is created with 0, then decrement(1) throws because 0 < 1
        // This exercises the "warn and create with 0" path
        assertThatThrownBy(() -> inventoryService.decrementInventory(99L, 1))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("decrementInventory: saves updated inventory to repository")
    void decrementInventory_savesCalled() {
        Inventory inv = Inventory.builder().id(1L).productId(10L).quantity(50).build();
        when(inventoryRepository.findByProductId(10L)).thenReturn(Optional.of(inv));
        when(inventoryRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        inventoryService.decrementInventory(10L, 10);

        verify(inventoryRepository, times(1)).save(inv);
        assertThat(inv.getQuantity()).isEqualTo(40);
    }
}
