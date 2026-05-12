package com.interview.flashsale.application;

import com.interview.catalog.domain.Product;
import com.interview.flashsale.api.dto.FlashSaleItemResponse;
import com.interview.flashsale.api.dto.PurchaseResponse;
import com.interview.flashsale.domain.*;
import com.interview.outbox.domain.OutboxEvent;
import com.interview.outbox.domain.OutboxEventRepository;
import com.interview.shared.exception.FlashSaleException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("FlashSaleApplicationService Tests")
class FlashSaleApplicationServiceTest {

    @Mock private FlashSaleSessionRepository sessionRepository;
    @Mock private FlashSaleItemRepository itemRepository;
    @Mock private FlashSaleOrderRepository orderRepository;
    @Mock private StockManager stockManager;
    @Mock private UserBalancePort userBalancePort;
    @Mock private OutboxEventRepository outboxEventRepository;
    @Spy  private ObjectMapper objectMapper;

    @InjectMocks
    private FlashSaleApplicationService flashSaleService;

    private FlashSaleSession activeSession;
    private FlashSaleItem item;
    private Product product;

    @BeforeEach
    void setUp() {
        activeSession = FlashSaleSession.builder()
                .id(1L).name("Morning Sale")
                .startTime(LocalDateTime.now().minusMinutes(30))
                .endTime(LocalDateTime.now().plusMinutes(30))
                .status(FlashSaleSession.SessionStatus.ACTIVE)
                .build();

        product = Product.builder()
                .id(10L).name("Flash Product").description("Great deal")
                .basePrice(new BigDecimal("500.00"))
                .build();

        item = FlashSaleItem.builder()
                .id(100L).session(activeSession).product(product)
                .quantity(50).soldQuantity(0)
                .salePrice(new BigDecimal("299.00"))
                .build();
    }

    // ── getCurrentItems ───────────────────────────────────────────────────────

    @Test
    @DisplayName("getCurrentItems: returns items for active sessions")
    void getCurrentItems_returnsItems() {
        when(sessionRepository.findActiveSessions(any(), any())).thenReturn(List.of(activeSession));
        when(itemRepository.findBySessionIds(List.of(1L))).thenReturn(List.of(item));

        List<FlashSaleItemResponse> result = flashSaleService.getCurrentItems();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getItemId()).isEqualTo(100L);
        assertThat(result.get(0).getProductName()).isEqualTo("Flash Product");
        assertThat(result.get(0).getSalePrice()).isEqualByComparingTo("299.00");
        assertThat(result.get(0).getRemainingQuantity()).isEqualTo(50);
    }

    @Test
    @DisplayName("getCurrentItems: returns empty list when no active sessions")
    void getCurrentItems_noActiveSessions() {
        when(sessionRepository.findActiveSessions(any(), any())).thenReturn(Collections.emptyList());

        List<FlashSaleItemResponse> result = flashSaleService.getCurrentItems();

        assertThat(result).isEmpty();
        verifyNoInteractions(itemRepository);
    }

    // ── purchase ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("purchase: succeeds for eligible user within active session")
    void purchase_success() {
        Long userId = 1L;
        Long itemId = 100L;
        String idempotencyKey = userId + ":" + itemId + ":" + LocalDate.now();

        when(orderRepository.existsByUserIdAndCreatedAtBetween(eq(userId), any(), any())).thenReturn(false);
        when(itemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(orderRepository.existsByIdempotencyKey(idempotencyKey)).thenReturn(false);
        when(itemRepository.incrementSoldQuantity(itemId)).thenReturn(1);
        FlashSaleOrder savedOrder = FlashSaleOrder.builder()
                .id(1L).amount(item.getSalePrice())
                .status("COMPLETED").idempotencyKey(idempotencyKey)
                .flashSaleItem(item).build();
        savedOrder.setUser(new com.interview.auth.domain.User());
        savedOrder.getUser().setId(userId);
        when(orderRepository.save(any())).thenReturn(savedOrder);
        when(outboxEventRepository.existsByIdempotencyKey(anyString())).thenReturn(false);
        when(outboxEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PurchaseResponse response = flashSaleService.purchase(userId, itemId);

        assertThat(response.getOrderId()).isEqualTo(1L);
        assertThat(response.getStatus()).isEqualTo("COMPLETED");
        assertThat(response.getAmount()).isEqualByComparingTo("299.00");
        verify(stockManager).decrement(itemId, 50);
        verify(userBalancePort).deductBalance(userId, item.getSalePrice());
        verify(stockManager).markUserPurchasedToday(userId);
    }

    @Test
    @DisplayName("purchase: throws when user already purchased today")
    void purchase_alreadyPurchasedToday() {
        Long userId = 1L;

        when(orderRepository.existsByUserIdAndCreatedAtBetween(eq(userId), any(), any())).thenReturn(true);

        assertThatThrownBy(() -> flashSaleService.purchase(userId, 100L))
                .isInstanceOf(FlashSaleException.class)
                .hasMessageContaining("already made a flash sale purchase today");

        verifyNoInteractions(itemRepository, stockManager, userBalancePort);
    }

    @Test
    @DisplayName("purchase: throws when flash sale item not found")
    void purchase_itemNotFound() {
        Long userId = 1L;

        when(orderRepository.existsByUserIdAndCreatedAtBetween(eq(userId), any(), any())).thenReturn(false);
        when(itemRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> flashSaleService.purchase(userId, 999L))
                .isInstanceOf(FlashSaleException.class)
                .hasMessageContaining("Flash sale item not found");
    }

    @Test
    @DisplayName("purchase: throws when session is not active")
    void purchase_sessionNotActive() {
        Long userId = 1L;

        FlashSaleSession futureSession = FlashSaleSession.builder()
                .id(2L).name("Future").startTime(LocalDateTime.now().plusHours(1))
                .endTime(LocalDateTime.now().plusHours(2))
                .status(FlashSaleSession.SessionStatus.ACTIVE).build();

        FlashSaleItem futureItem = FlashSaleItem.builder()
                .id(200L).session(futureSession).product(product)
                .quantity(10).soldQuantity(0)
                .salePrice(new BigDecimal("199.00")).build();

        when(orderRepository.existsByUserIdAndCreatedAtBetween(eq(userId), any(), any())).thenReturn(false);
        when(itemRepository.findById(200L)).thenReturn(Optional.of(futureItem));

        assertThatThrownBy(() -> flashSaleService.purchase(userId, 200L))
                .isInstanceOf(FlashSaleException.class)
                .hasMessageContaining("not available in an active flash sale session");
    }

    @Test
    @DisplayName("purchase: throws for duplicate idempotency key")
    void purchase_duplicateIdempotencyKey() {
        Long userId = 1L;
        Long itemId = 100L;
        String idempotencyKey = userId + ":" + itemId + ":" + LocalDate.now();

        when(orderRepository.existsByUserIdAndCreatedAtBetween(eq(userId), any(), any())).thenReturn(false);
        when(itemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(orderRepository.existsByIdempotencyKey(idempotencyKey)).thenReturn(true);

        assertThatThrownBy(() -> flashSaleService.purchase(userId, itemId))
                .isInstanceOf(FlashSaleException.class)
                .hasMessageContaining("Duplicate purchase request");
    }

    @Test
    @DisplayName("purchase: rolls back Redis stock when DB guard rejects (oversell protection)")
    void purchase_dbGuardRejectRollback() {
        Long userId = 1L;
        Long itemId = 100L;
        String idempotencyKey = userId + ":" + itemId + ":" + LocalDate.now();

        when(orderRepository.existsByUserIdAndCreatedAtBetween(eq(userId), any(), any())).thenReturn(false);
        when(itemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(orderRepository.existsByIdempotencyKey(idempotencyKey)).thenReturn(false);
        when(itemRepository.incrementSoldQuantity(itemId)).thenReturn(0); // DB guard rejects

        assertThatThrownBy(() -> flashSaleService.purchase(userId, itemId))
                .isInstanceOf(FlashSaleException.class)
                .hasMessageContaining("sold out");

        verify(stockManager).decrement(itemId, item.getRemainingQuantity());
        verify(stockManager).increment(itemId); // Redis rollback
        verifyNoInteractions(userBalancePort);
    }

    @Test
    @DisplayName("purchase: rolls back Redis stock when balance deduction fails")
    void purchase_balanceDeductionFailureRollback() {
        Long userId = 1L;
        Long itemId = 100L;
        String idempotencyKey = userId + ":" + itemId + ":" + LocalDate.now();

        when(orderRepository.existsByUserIdAndCreatedAtBetween(eq(userId), any(), any())).thenReturn(false);
        when(itemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(orderRepository.existsByIdempotencyKey(idempotencyKey)).thenReturn(false);
        when(itemRepository.incrementSoldQuantity(itemId)).thenReturn(1);
        doThrow(new FlashSaleException("Insufficient balance"))
                .when(userBalancePort).deductBalance(userId, item.getSalePrice());

        assertThatThrownBy(() -> flashSaleService.purchase(userId, itemId))
                .isInstanceOf(FlashSaleException.class)
                .hasMessageContaining("Insufficient balance");

        verify(stockManager).increment(itemId); // Redis rollback
        verify(orderRepository, never()).save(any());
    }

    @Test
    @DisplayName("purchase: publishes outbox event for inventory synchronization")
    void purchase_publishesOutboxEvent() {
        Long userId = 1L;
        Long itemId = 100L;

        when(orderRepository.existsByUserIdAndCreatedAtBetween(eq(userId), any(), any())).thenReturn(false);
        when(itemRepository.findById(itemId)).thenReturn(Optional.of(item));
        when(orderRepository.existsByIdempotencyKey(anyString())).thenReturn(false);
        when(itemRepository.incrementSoldQuantity(itemId)).thenReturn(1);

        FlashSaleOrder savedOrder = FlashSaleOrder.builder()
                .id(42L).amount(item.getSalePrice()).status("COMPLETED")
                .idempotencyKey(userId + ":" + itemId + ":" + LocalDate.now())
                .flashSaleItem(item).build();
        savedOrder.setUser(new com.interview.auth.domain.User());
        savedOrder.getUser().setId(userId);
        when(orderRepository.save(any())).thenReturn(savedOrder);
        when(outboxEventRepository.existsByIdempotencyKey("inv:order:42")).thenReturn(false);
        when(outboxEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        flashSaleService.purchase(userId, itemId);

        verify(outboxEventRepository).save(argThat(event ->
                "INVENTORY_DECREMENT".equals(event.getEventType())
                && event.getStatus() == OutboxEvent.EventStatus.PENDING
        ));
    }
}
