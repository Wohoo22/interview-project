package com.interview.flashsale.application;

import com.interview.flashsale.api.dto.FlashSaleItemResponse;
import com.interview.flashsale.api.dto.PurchaseResponse;
import com.interview.flashsale.domain.*;
import com.interview.outbox.domain.OutboxEvent;
import com.interview.outbox.domain.OutboxEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Application Service — orchestrates the flash sale use cases.
 * All business rules live in domain objects; this class only coordinates them.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FlashSaleApplicationService {

    private final FlashSaleSessionRepository sessionRepository;
    private final FlashSaleItemRepository itemRepository;
    private final FlashSaleOrderRepository orderRepository;
    private final StockManager stockManager;
    private final UserBalancePort userBalancePort;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public List<FlashSaleItemResponse> getCurrentItems() {
        LocalDateTime now = LocalDateTime.now();
        List<FlashSaleSession> sessions = sessionRepository.findActiveSessions(
                FlashSaleSession.SessionStatus.ACTIVE, now);
        if (sessions.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> sessionIds = sessions.stream().map(FlashSaleSession::getId).collect(Collectors.toList());
        List<FlashSaleItem> items = itemRepository.findBySessionIds(sessionIds);
        Map<Long, FlashSaleSession> sessionMap = sessions.stream()
                .collect(Collectors.toMap(FlashSaleSession::getId, s -> s));

        return items.stream()
                .map(item -> toResponse(item, sessionMap.get(item.getSession().getId())))
                .collect(Collectors.toList());
    }

    @Transactional
    public PurchaseResponse purchase(Long userId, Long flashSaleItemId) {
        LocalDateTime now = LocalDateTime.now();

        // 1. Daily purchase limit check (DB)
        if (orderRepository.existsByUserIdAndCreatedAtBetween(
                userId, LocalDate.now().atStartOfDay(), LocalDate.now().atTime(LocalTime.MAX))) {
            throw new com.interview.shared.exception.FlashSaleException(
                    "You have already made a flash sale purchase today");
        }

        // 2. Load item and run domain validation (session window + stock check)
        FlashSaleItem item = itemRepository.findById(flashSaleItemId)
                .orElseThrow(() -> new com.interview.shared.exception.FlashSaleException("Flash sale item not found"));
        item.validatePurchasable(now);

        // 3. Idempotency guard
        String idempotencyKey = userId + ":" + flashSaleItemId + ":" + LocalDate.now();
        if (orderRepository.existsByIdempotencyKey(idempotencyKey)) {
            throw new com.interview.shared.exception.FlashSaleException("Duplicate purchase request");
        }

        // 4. Atomic stock decrement (Redis, via StockManager port)
        stockManager.decrement(flashSaleItemId, item.getRemainingQuantity());

        // 5. DB guard — prevents oversell if Redis is reset or inconsistent
        int updated = itemRepository.incrementSoldQuantity(flashSaleItemId);
        if (updated == 0) {
            stockManager.increment(flashSaleItemId); // Redis rollback
            throw new com.interview.shared.exception.FlashSaleException("Sorry, this item is sold out");
        }

        // 6. Balance deduction (cross-context via UserBalancePort)
        try {
            userBalancePort.deductBalance(userId, item.getSalePrice());
        } catch (Exception e) {
            stockManager.increment(flashSaleItemId); // Redis rollback
            throw e;
        }

        // 7. Persist the order
        FlashSaleOrder order = FlashSaleOrder.builder()
                .user(new com.interview.auth.domain.User())
                .flashSaleItem(item)
                .amount(item.getSalePrice())
                .status("COMPLETED")
                .idempotencyKey(idempotencyKey)
                .build();
        order.getUser().setId(userId);
        order = orderRepository.save(order);

        // 8. Publish outbox event for async inventory sync
        publishInventoryEvent(item.getProduct().getId(), order.getId());

        // 9. Cache today's purchase flag in Redis
        stockManager.markUserPurchasedToday(userId);

        return PurchaseResponse.builder()
                .orderId(order.getId())
                .idempotencyKey(order.getIdempotencyKey())
                .amount(order.getAmount())
                .status(order.getStatus())
                .createdAt(order.getCreatedAt())
                .build();
    }

    private void publishInventoryEvent(Long productId, Long orderId) {
        try {
            String key = "inv:order:" + orderId;
            if (!outboxEventRepository.existsByIdempotencyKey(key)) {
                String payload = objectMapper.writeValueAsString(
                        Map.of("productId", productId, "orderId", orderId, "delta", 1));
                outboxEventRepository.save(OutboxEvent.builder()
                        .eventType("INVENTORY_DECREMENT")
                        .aggregateId(String.valueOf(productId))
                        .payload(payload)
                        .status(OutboxEvent.EventStatus.PENDING)
                        .idempotencyKey(key)
                        .build());
            }
        } catch (Exception e) {
            log.error("Failed to publish inventory outbox event for orderId={}", orderId, e);
        }
    }

    private FlashSaleItemResponse toResponse(FlashSaleItem item, FlashSaleSession session) {
        return FlashSaleItemResponse.builder()
                .itemId(item.getId())
                .productId(item.getProduct().getId())
                .productName(item.getProduct().getName())
                .productDescription(item.getProduct().getDescription())
                .basePrice(item.getProduct().getBasePrice())
                .salePrice(item.getSalePrice())
                .quantity(item.getQuantity())
                .soldQuantity(item.getSoldQuantity())
                .remainingQuantity(item.getRemainingQuantity())
                .sessionId(session.getId())
                .sessionName(session.getName())
                .sessionStartTime(session.getStartTime())
                .sessionEndTime(session.getEndTime())
                .build();
    }
}
