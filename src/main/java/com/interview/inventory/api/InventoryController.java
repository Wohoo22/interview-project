package com.interview.inventory.api;

import com.interview.inventory.application.InventoryApplicationService;
import com.interview.shared.api.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryApplicationService inventoryService;

    @GetMapping("/{productId}")
    public ResponseEntity<ApiResponse<?>> getInventory(@PathVariable Long productId) {
        return inventoryService.getInventory(productId)
                .<ResponseEntity<ApiResponse<?>>>map(inv -> {
                    Map<String, Object> data = new LinkedHashMap<>();
                    data.put("productId", productId);
                    data.put("quantity", inv.getQuantity());
                    data.put("lastSyncAt", inv.getLastSyncAt());
                    return ResponseEntity.ok(ApiResponse.ok(data));
                })
                .orElse(ResponseEntity.ok(ApiResponse.error("Inventory not found for product " + productId)));
    }
}
