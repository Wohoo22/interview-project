package com.interview.inventory.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

@DisplayName("Inventory Domain Tests")
class InventoryTest {

    @Test
    @DisplayName("decrement: reduces quantity by delta")
    void decrement_success() {
        Inventory inventory = Inventory.builder()
                .id(1L).productId(10L).quantity(100).build();

        inventory.decrement(30);

        assertThat(inventory.getQuantity()).isEqualTo(70);
    }

    @Test
    @DisplayName("decrement: reduces to zero when delta equals quantity")
    void decrement_toZero() {
        Inventory inventory = Inventory.builder()
                .id(1L).productId(10L).quantity(50).build();

        inventory.decrement(50);

        assertThat(inventory.getQuantity()).isZero();
    }

    @Test
    @DisplayName("decrement: throws when delta exceeds quantity")
    void decrement_exceedsQuantity() {
        Inventory inventory = Inventory.builder()
                .id(1L).productId(10L).quantity(10).build();

        assertThatThrownBy(() -> inventory.decrement(11))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Cannot decrement inventory below zero");
    }

    @Test
    @DisplayName("decrement: multiple decrements accumulate correctly")
    void decrement_multiple() {
        Inventory inventory = Inventory.builder()
                .id(1L).productId(10L).quantity(100).build();

        inventory.decrement(20);
        inventory.decrement(30);

        assertThat(inventory.getQuantity()).isEqualTo(50);
    }
}
