package com.interview.flashsale.api;

import com.interview.flashsale.api.dto.FlashSaleItemResponse;
import com.interview.flashsale.api.dto.PurchaseRequest;
import com.interview.flashsale.api.dto.PurchaseResponse;
import com.interview.flashsale.application.FlashSaleApplicationService;
import com.interview.shared.api.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/flash-sale")
@RequiredArgsConstructor
public class FlashSaleController {

    private final FlashSaleApplicationService flashSaleService;

    @GetMapping("/current")
    public ResponseEntity<ApiResponse<List<FlashSaleItemResponse>>> getCurrentItems() {
        return ResponseEntity.ok(ApiResponse.ok(flashSaleService.getCurrentItems()));
    }

    @PostMapping("/purchase")
    public ResponseEntity<ApiResponse<PurchaseResponse>> purchase(
            @Valid @RequestBody PurchaseRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {
        Long userId = Long.parseLong(userDetails.getUsername());
        PurchaseResponse response = flashSaleService.purchase(userId, request.getFlashSaleItemId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response));
    }
}
