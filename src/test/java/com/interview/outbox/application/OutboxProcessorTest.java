package com.interview.outbox.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interview.inventory.application.InventoryApplicationService;
import com.interview.outbox.domain.OutboxEvent;
import com.interview.outbox.domain.OutboxEventRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("OutboxProcessor Tests")
class OutboxProcessorTest {

    @Mock private OutboxEventRepository outboxEventRepository;
    @Mock private InventoryApplicationService inventoryService;
    @Spy  private ObjectMapper objectMapper;

    @InjectMocks
    private OutboxProcessor outboxProcessor;

    @Test
    @DisplayName("process: dispatches INVENTORY_DECREMENT and marks event as PROCESSED")
    void process_inventoryDecrement_success() throws Exception {
        String payload = "{\"productId\":10,\"orderId\":1,\"delta\":1}";
        OutboxEvent event = OutboxEvent.builder()
                .id(1L).eventType("INVENTORY_DECREMENT")
                .aggregateId("10").payload(payload)
                .status(OutboxEvent.EventStatus.PENDING)
                .idempotencyKey("inv:order:1")
                .build();

        when(outboxEventRepository.findPendingEvents()).thenReturn(List.of(event));
        when(outboxEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        outboxProcessor.process();

        verify(inventoryService).decrementInventory(10L, 1);
        assertThat(event.getStatus()).isEqualTo(OutboxEvent.EventStatus.PROCESSED);
        assertThat(event.getProcessedAt()).isNotNull();
        verify(outboxEventRepository).save(event);
    }

    @Test
    @DisplayName("process: marks event as FAILED when inventory service throws")
    void process_inventoryDecrement_failure() throws Exception {
        String payload = "{\"productId\":10,\"orderId\":1,\"delta\":1}";
        OutboxEvent event = OutboxEvent.builder()
                .id(1L).eventType("INVENTORY_DECREMENT")
                .aggregateId("10").payload(payload)
                .status(OutboxEvent.EventStatus.PENDING)
                .idempotencyKey("inv:order:1")
                .build();

        when(outboxEventRepository.findPendingEvents()).thenReturn(List.of(event));
        doThrow(new RuntimeException("DB error")).when(inventoryService).decrementInventory(anyLong(), anyInt());
        when(outboxEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        outboxProcessor.process();

        assertThat(event.getStatus()).isEqualTo(OutboxEvent.EventStatus.FAILED);
        verify(outboxEventRepository).save(event);
    }

    @Test
    @DisplayName("process: no-op when there are no pending events")
    void process_noPendingEvents() {
        when(outboxEventRepository.findPendingEvents()).thenReturn(List.of());

        outboxProcessor.process();

        verifyNoInteractions(inventoryService);
        verify(outboxEventRepository, never()).save(any());
    }

    @Test
    @DisplayName("process: handles multiple events in single run")
    void process_multipleEvents() throws Exception {
        String payload1 = "{\"productId\":10,\"orderId\":1,\"delta\":1}";
        String payload2 = "{\"productId\":20,\"orderId\":2,\"delta\":1}";

        OutboxEvent event1 = OutboxEvent.builder().id(1L)
                .eventType("INVENTORY_DECREMENT").aggregateId("10")
                .payload(payload1).status(OutboxEvent.EventStatus.PENDING)
                .idempotencyKey("inv:order:1").build();
        OutboxEvent event2 = OutboxEvent.builder().id(2L)
                .eventType("INVENTORY_DECREMENT").aggregateId("20")
                .payload(payload2).status(OutboxEvent.EventStatus.PENDING)
                .idempotencyKey("inv:order:2").build();

        when(outboxEventRepository.findPendingEvents()).thenReturn(List.of(event1, event2));
        when(outboxEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        outboxProcessor.process();

        verify(inventoryService).decrementInventory(10L, 1);
        verify(inventoryService).decrementInventory(20L, 1);
        assertThat(event1.getStatus()).isEqualTo(OutboxEvent.EventStatus.PROCESSED);
        assertThat(event2.getStatus()).isEqualTo(OutboxEvent.EventStatus.PROCESSED);
    }

    @Test
    @DisplayName("process: ignores unknown event types without failure")
    void process_unknownEventType() {
        OutboxEvent event = OutboxEvent.builder()
                .id(1L).eventType("UNKNOWN_EVENT")
                .aggregateId("1").payload("{}")
                .status(OutboxEvent.EventStatus.PENDING)
                .idempotencyKey("unknown:1")
                .build();

        when(outboxEventRepository.findPendingEvents()).thenReturn(List.of(event));
        when(outboxEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        outboxProcessor.process();

        assertThat(event.getStatus()).isEqualTo(OutboxEvent.EventStatus.PROCESSED);
        verifyNoInteractions(inventoryService);
    }
}
