package com.interview.outbox.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.inventory.application.InventoryApplicationService;
import com.interview.outbox.domain.OutboxEvent;
import com.interview.outbox.domain.OutboxEvent.EventStatus;
import com.interview.outbox.domain.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Outbox processor — polls for PENDING events and dispatches them.
 * Runs every 5 seconds. Idempotency keys prevent duplicate processing
 * even if multiple instances run concurrently.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxProcessor {

    private final OutboxEventRepository outboxEventRepository;
    private final InventoryApplicationService inventoryService;
    private final ObjectMapper objectMapper;

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void process() {
        List<OutboxEvent> events = outboxEventRepository.findPendingEvents();
        for (OutboxEvent event : events) {
            try {
                dispatch(event);
                event.setStatus(EventStatus.PROCESSED);
                event.setProcessedAt(LocalDateTime.now());
            } catch (Exception e) {
                log.error("Failed to process outbox event id={} type={}", event.getId(), event.getEventType(), e);
                event.setStatus(EventStatus.FAILED);
            }
            outboxEventRepository.save(event);
        }
    }

    private void dispatch(OutboxEvent event) throws Exception {
        switch (event.getEventType()) {
            case "INVENTORY_DECREMENT" -> {
                JsonNode payload = objectMapper.readTree(event.getPayload());
                Long productId = payload.get("productId").asLong();
                int delta = payload.get("delta").asInt(1);
                inventoryService.decrementInventory(productId, delta);
                log.info("Inventory decremented productId={} delta={}", productId, delta);
            }
            default -> log.warn("Unknown outbox event type: {}", event.getEventType());
        }
    }
}
