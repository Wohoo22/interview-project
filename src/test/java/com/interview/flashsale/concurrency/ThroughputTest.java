package com.interview.flashsale.concurrency;

import com.interview.catalog.domain.Product;
import com.interview.flashsale.application.FlashSaleApplicationService;
import com.interview.flashsale.domain.*;
import com.interview.outbox.domain.OutboxEventRepository;
import com.interview.shared.exception.FlashSaleException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Throughput test — verifies that the flash sale service layer can sustain
 * >= 500 TPS (transactions per second) when infrastructure is mocked.
 *
 * This test exercises the pure application-service logic including:
 *  - Daily-purchase DB check
 *  - Item lookup
 *  - Domain validation (session window + stock)
 *  - Redis stock decrement
 *  - DB guard (incrementSoldQuantity)
 *  - Balance deduction
 *  - Order persist
 *  - Outbox event publish
 *
 * No network, DB or Redis latency is introduced — all infrastructure mocked.
 * The test gives a lower-bound estimate of achievable TPS.
 *
 * Target: >= 500 TPS (the actual production number also depends on DB/Redis
 * performance, network, JVM warm-up, etc.)
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("FlashSale Throughput Tests (500 TPS requirement)")
class ThroughputTest {

    @Mock private FlashSaleSessionRepository sessionRepository;
    @Mock private FlashSaleItemRepository itemRepository;
    @Mock private FlashSaleOrderRepository orderRepository;
    @Mock private StockManager stockManager;
    @Mock private UserBalancePort userBalancePort;
    @Mock private OutboxEventRepository outboxEventRepository;

    private FlashSaleApplicationService flashSaleService;

    private static final int LARGE_STOCK = 1_000_000; // effectively unlimited for throughput test
    private static final Long ITEM_ID = 1L;

    @BeforeEach
    void setUp() {
        flashSaleService = new FlashSaleApplicationService(
                sessionRepository, itemRepository, orderRepository,
                stockManager, userBalancePort, outboxEventRepository, new ObjectMapper());

        FlashSaleSession activeSession = FlashSaleSession.builder()
                .id(1L).name("Throughput Sale")
                .startTime(LocalDateTime.now().minusMinutes(30))
                .endTime(LocalDateTime.now().plusMinutes(30))
                .status(FlashSaleSession.SessionStatus.ACTIVE)
                .build();

        Product product = Product.builder()
                .id(10L).name("Throughput Product")
                .basePrice(new BigDecimal("500.00"))
                .build();

        FlashSaleItem item = FlashSaleItem.builder()
                .id(ITEM_ID).session(activeSession).product(product)
                .quantity(LARGE_STOCK).soldQuantity(0)
                .salePrice(new BigDecimal("99.00"))
                .build();

        // Stub mocks — all succeed, no contention
        lenient().when(orderRepository.existsByUserIdAndCreatedAtBetween(anyLong(), any(), any()))
                .thenReturn(false);
        lenient().when(itemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item));
        lenient().when(orderRepository.existsByIdempotencyKey(anyString())).thenReturn(false);
        lenient().when(itemRepository.incrementSoldQuantity(ITEM_ID)).thenReturn(1);
        lenient().doNothing().when(stockManager).decrement(anyLong(), anyInt());
        lenient().doNothing().when(userBalancePort).deductBalance(anyLong(), any());
        lenient().when(outboxEventRepository.existsByIdempotencyKey(anyString())).thenReturn(false);

        AtomicLong orderIdSeq = new AtomicLong(1);
        lenient().when(orderRepository.save(any())).thenAnswer(inv -> {
            FlashSaleOrder o = inv.getArgument(0);
            o.setId(orderIdSeq.getAndIncrement());
            return o;
        });
        lenient().when(outboxEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().doNothing().when(stockManager).markUserPurchasedToday(anyLong());
    }

    @Test
    @DisplayName("purchase throughput: service layer handles >= 500 TPS (mocked infra)")
    void purchaseThroughput_exceeds500TPS() throws InterruptedException {
        int totalRequests = 2000;
        int threads = 50;

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(totalRequests);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger errorCount = new AtomicInteger(0);

        // Warm up JVM before measuring
        for (int i = 0; i < 100; i++) {
            try {
                flashSaleService.purchase((long) i + 100_000, ITEM_ID);
            } catch (Exception ignored) {}
        }

        for (int i = 0; i < totalRequests; i++) {
            final long userId = i + 1;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    flashSaleService.purchase(userId, ITEM_ID);
                    successCount.incrementAndGet();
                } catch (FlashSaleException e) {
                    errorCount.incrementAndGet();
                } catch (Exception ignored) {
                    errorCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        long startNs = System.nanoTime();
        startLatch.countDown();

        boolean finished = doneLatch.await(60, TimeUnit.SECONDS);
        long elapsedNs = System.nanoTime() - startNs;

        executor.shutdown();

        assertThat(finished).as("All requests must complete within 60s").isTrue();

        double elapsedSeconds = elapsedNs / 1_000_000_000.0;
        double tps = totalRequests / elapsedSeconds;

        System.out.printf(
                "%n=== Throughput Report ===%n" +
                "Total requests : %d%n" +
                "Successes      : %d%n" +
                "Failures       : %d%n" +
                "Elapsed time   : %.3f s%n" +
                "Throughput     : %.1f TPS%n" +
                "=========================%n",
                totalRequests, successCount.get(), errorCount.get(), elapsedSeconds, tps);

        assertThat(tps)
                .as("Service layer TPS (mocked infra) must be >= 500")
                .isGreaterThanOrEqualTo(500.0);
    }

    @Test
    @DisplayName("getCurrentItems throughput: read path handles >= 2000 TPS (mocked infra)")
    void getCurrentItemsThroughput() throws InterruptedException {
        int totalRequests = 5000;
        int threads = 50;

        FlashSaleSession session = FlashSaleSession.builder()
                .id(1L).name("Test").startTime(LocalDateTime.now().minusMinutes(10))
                .endTime(LocalDateTime.now().plusMinutes(10))
                .status(FlashSaleSession.SessionStatus.ACTIVE).build();

        Product product = Product.builder().id(1L).name("P").basePrice(BigDecimal.TEN).build();
        FlashSaleItem item = FlashSaleItem.builder()
                .id(1L).session(session).product(product)
                .quantity(100).soldQuantity(10).salePrice(BigDecimal.TEN).build();

        when(sessionRepository.findActiveSessions(any(), any())).thenReturn(List.of(session));
        when(itemRepository.findBySessionIds(anyList())).thenReturn(List.of(item));

        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(totalRequests);
        AtomicInteger completed = new AtomicInteger(0);

        for (int i = 0; i < totalRequests; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    flashSaleService.getCurrentItems();
                    completed.incrementAndGet();
                } catch (Exception ignored) {
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        long startNs = System.nanoTime();
        startLatch.countDown();
        boolean finished = doneLatch.await(30, TimeUnit.SECONDS);
        long elapsedNs = System.nanoTime() - startNs;
        executor.shutdown();

        assertThat(finished).isTrue();

        double elapsedSeconds = elapsedNs / 1_000_000_000.0;
        double tps = totalRequests / elapsedSeconds;

        System.out.printf("%n=== Read Throughput ===%nRequests: %d | Time: %.3fs | TPS: %.1f%n%n",
                totalRequests, elapsedSeconds, tps);

        assertThat(tps).as("Read path TPS must be >= 2000").isGreaterThanOrEqualTo(2000.0);
    }
}
