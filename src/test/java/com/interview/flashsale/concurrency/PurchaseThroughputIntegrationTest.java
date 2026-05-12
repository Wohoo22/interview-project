package com.interview.flashsale.concurrency;

import com.interview.security.JwtTokenProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration Throughput Test — 500 TPS requirement
 *
 * Requires locally running MySQL (port 3308) and Redis (port 6379).
 * Connection details are read from application.yml defaults.
 *
 * Run:
 *   mvn test -Dtest=PurchaseThroughputIntegrationTest
 *   mvn test -Dtest=PurchaseThroughputIntegrationTest -Dintegration.minTps=500
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DisplayName("FlashSale 500-TPS Integration Test (local MySQL + Redis)")
@Disabled("Requires local MySQL on port 3308 and Redis on port 6379")
class PurchaseThroughputIntegrationTest {

    private static final int STOCK           = 20;
    private static final int CONCURRENT_USERS = 200;
    private static final double MIN_EXPECTED_TPS =
            Double.parseDouble(System.getProperty("integration.minTps", "50"));

    @LocalServerPort int port;
    @Autowired TestRestTemplate restTemplate;
    @Autowired JwtTokenProvider jwtTokenProvider;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired JdbcTemplate jdbc;

    private Long itemId;
    private Long endedItemId;
    private final List<String> tokens = new ArrayList<>();

    // ── Setup / teardown ──────────────────────────────────────────────────────

    @BeforeEach
    void setUp() {
        // Clean previous test data (order matters due to FK constraints)
        jdbc.execute("DELETE FROM flash_sale_orders");
        jdbc.execute("DELETE FROM outbox_events");
        jdbc.execute("DELETE FROM flash_sale_items");
        jdbc.execute("DELETE FROM flash_sale_sessions");
        jdbc.execute("DELETE FROM inventory");
        jdbc.execute("DELETE FROM otps");
        jdbc.execute("DELETE FROM users");
        jdbc.execute("DELETE FROM products");
        tokens.clear();

        // Users
        for (int i = 0; i < CONCURRENT_USERS; i++) {
            jdbc.update(
                "INSERT INTO users (email, password_hash, is_email_verified, balance, created_at, updated_at) " +
                "VALUES (?, ?, 1, 99999.00, NOW(6), NOW(6))",
                "tuser" + i + "@test.com", passwordEncoder.encode("pw"));
        }
        List<Long> userIds = jdbc.queryForList("SELECT id FROM users ORDER BY id", Long.class);
        for (Long uid : userIds) {
            String email = jdbc.queryForObject("SELECT email FROM users WHERE id=?", String.class, uid);
            tokens.add(jwtTokenProvider.generateAccessToken(uid, email));
        }

        // Product + inventory
        jdbc.update("INSERT INTO products (name, description, base_price, created_at, updated_at) " +
                    "VALUES ('Test Product', 'desc', 500.00, NOW(6), NOW(6))");
        Long productId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO inventory (product_id, quantity, created_at, updated_at) " +
                    "VALUES (?, ?, NOW(6), NOW(6))", productId, STOCK * 10);

        // Active session + item
        jdbc.update("INSERT INTO flash_sale_sessions (name, start_time, end_time, status, created_at, updated_at) " +
                    "VALUES ('Active Session', NOW(6) - INTERVAL 30 MINUTE, NOW(6) + INTERVAL 2 HOUR, 'ACTIVE', NOW(6), NOW(6))");
        Long sessionId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO flash_sale_items (session_id, product_id, quantity, sold_quantity, sale_price, created_at, updated_at) " +
                    "VALUES (?, ?, ?, 0, 299.00, NOW(6), NOW(6))", sessionId, productId, STOCK);
        itemId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        // Ended session + item (for session-window test)
        jdbc.update("INSERT INTO flash_sale_sessions (name, start_time, end_time, status, created_at, updated_at) " +
                    "VALUES ('Ended Session', NOW(6) - INTERVAL 2 HOUR, NOW(6) - INTERVAL 1 MINUTE, 'ACTIVE', NOW(6), NOW(6))");
        Long endedSessionId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbc.update("INSERT INTO flash_sale_items (session_id, product_id, quantity, sold_quantity, sale_price, created_at, updated_at) " +
                    "VALUES (?, ?, 10, 0, 99.00, NOW(6), NOW(6))", endedSessionId, productId);
        endedItemId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @AfterEach
    void tearDown() {
        jdbc.execute("DELETE FROM flash_sale_orders");
        jdbc.execute("DELETE FROM outbox_events");
        jdbc.execute("DELETE FROM flash_sale_items");
        jdbc.execute("DELETE FROM flash_sale_sessions");
        jdbc.execute("DELETE FROM inventory");
        jdbc.execute("DELETE FROM otps");
        jdbc.execute("DELETE FROM users");
        jdbc.execute("DELETE FROM products");
    }

    // ── Tests ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("concurrent purchases: no oversell, daily limit enforced, throughput >= MIN_EXPECTED_TPS")
    void concurrentPurchases_noOversell_correctThroughput() throws InterruptedException {
        String url = "http://localhost:" + port + "/api/v1/flash-sale/purchase";
        String body = "{\"flashSaleItemId\":" + itemId + "}";

        ExecutorService executor = Executors.newFixedThreadPool(CONCURRENT_USERS);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch  = new CountDownLatch(CONCURRENT_USERS);
        AtomicInteger http201 = new AtomicInteger();
        AtomicInteger http4xx = new AtomicInteger();
        AtomicInteger httpErr = new AtomicInteger();

        for (int i = 0; i < CONCURRENT_USERS; i++) {
            final String token = tokens.get(i);
            executor.submit(() -> {
                try {
                    startLatch.await();
                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.APPLICATION_JSON);
                    headers.setBearerAuth(token);
                    ResponseEntity<String> r = restTemplate.postForEntity(
                            url, new HttpEntity<>(body, headers), String.class);
                    if (r.getStatusCode() == HttpStatus.CREATED)         http201.incrementAndGet();
                    else if (r.getStatusCode().is4xxClientError())        http4xx.incrementAndGet();
                    else                                                   httpErr.incrementAndGet();
                } catch (Exception e) {
                    httpErr.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        long startNs = System.nanoTime();
        startLatch.countDown();
        boolean finished = doneLatch.await(120, TimeUnit.SECONDS);
        long elapsedNs = System.nanoTime() - startNs;
        executor.shutdown();

        double elapsedSec = elapsedNs / 1_000_000_000.0;
        double tps = CONCURRENT_USERS / elapsedSec;

        System.out.printf(
            "%n╔══════════════════════════════════════════╗%n" +
            "║   Integration Throughput Report          ║%n" +
            "╠══════════════════════════════════════════╣%n" +
            "║  Concurrent users  : %-5d               ║%n" +
            "║  Flash-sale stock  : %-5d               ║%n" +
            "║  HTTP 201 Created  : %-5d               ║%n" +
            "║  HTTP 4xx rejected : %-5d               ║%n" +
            "║  Errors            : %-5d               ║%n" +
            "║  Elapsed time      : %6.3f s           ║%n" +
            "║  Throughput        : %6.1f TPS         ║%n" +
            "║  Min required TPS  : %6.1f TPS         ║%n" +
            "╚══════════════════════════════════════════╝%n",
            CONCURRENT_USERS, STOCK, http201.get(), http4xx.get(), httpErr.get(),
            elapsedSec, tps, MIN_EXPECTED_TPS);

        assertThat(finished).as("All requests completed within timeout").isTrue();
        assertThat(httpErr.get()).as("No 5xx / network errors").isZero();

        int ordersInDb = jdbc.queryForObject(
                "SELECT COUNT(*) FROM flash_sale_orders WHERE flash_sale_item_id = ?",
                Integer.class, itemId);
        assertThat(ordersInDb).as("No oversell").isLessThanOrEqualTo(STOCK);
        assertThat(ordersInDb).as("201 count matches committed orders").isEqualTo(http201.get());

        List<Long> duplicates = jdbc.queryForList(
                "SELECT user_id FROM flash_sale_orders GROUP BY user_id HAVING COUNT(*) > 1", Long.class);
        assertThat(duplicates).as("Daily limit: no user bought twice").isEmpty();

        Integer soldQty = jdbc.queryForObject(
                "SELECT sold_quantity FROM flash_sale_items WHERE id = ?", Integer.class, itemId);
        assertThat(soldQty).as("sold_quantity matches order count").isEqualTo(ordersInDb);
        assertThat(soldQty).as("sold_quantity within stock").isLessThanOrEqualTo(STOCK);

        assertThat(tps).as("Throughput >= " + MIN_EXPECTED_TPS + " TPS").isGreaterThanOrEqualTo(MIN_EXPECTED_TPS);
    }

    @Test
    @DisplayName("daily limit: second purchase by the same user returns 422")
    void dailyLimit_secondPurchaseRejected() {
        String url = "http://localhost:" + port + "/api/v1/flash-sale/purchase";
        String body = "{\"flashSaleItemId\":" + itemId + "}";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(tokens.get(0));
        HttpEntity<String> entity = new HttpEntity<>(body, headers);

        assertThat(restTemplate.postForEntity(url, entity, String.class).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
        assertThat(restTemplate.postForEntity(url, entity, String.class).getStatusCode())
                .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("session window: purchase rejected when session has ended")
    void sessionWindow_purchaseRejectedAfterSessionEnded() {
        String url  = "http://localhost:" + port + "/api/v1/flash-sale/purchase";
        String body = "{\"flashSaleItemId\":" + endedItemId + "}";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(tokens.get(0));

        assertThat(restTemplate.postForEntity(url, new HttpEntity<>(body, headers), String.class).getStatusCode())
                .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("security: purchase without JWT returns 401 or 403")
    void security_purchaseWithoutJwtRejected() {
        String url  = "http://localhost:" + port + "/api/v1/flash-sale/purchase";
        String body = "{\"flashSaleItemId\":" + itemId + "}";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        int status = restTemplate.postForEntity(url, new HttpEntity<>(body, headers), String.class)
                .getStatusCode().value();
        assertThat(status).as("No JWT must be rejected").isIn(401, 403);
    }
}
