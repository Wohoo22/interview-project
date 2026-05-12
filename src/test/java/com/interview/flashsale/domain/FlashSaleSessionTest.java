package com.interview.flashsale.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.*;

@DisplayName("FlashSaleSession Domain Tests")
class FlashSaleSessionTest {

    private FlashSaleSession buildSession(LocalDateTime start, LocalDateTime end,
                                          FlashSaleSession.SessionStatus status) {
        return FlashSaleSession.builder()
                .id(1L)
                .name("Morning Sale")
                .startTime(start)
                .endTime(end)
                .status(status)
                .build();
    }

    @Test
    @DisplayName("isCurrentlyActive: returns true when now is within session window and ACTIVE")
    void isCurrentlyActive_true() {
        FlashSaleSession session = buildSession(
                LocalDateTime.now().minusMinutes(30),
                LocalDateTime.now().plusMinutes(30),
                FlashSaleSession.SessionStatus.ACTIVE);

        assertThat(session.isCurrentlyActive(LocalDateTime.now())).isTrue();
    }

    @Test
    @DisplayName("isCurrentlyActive: returns false when session is INACTIVE")
    void isCurrentlyActive_inactive() {
        FlashSaleSession session = buildSession(
                LocalDateTime.now().minusMinutes(30),
                LocalDateTime.now().plusMinutes(30),
                FlashSaleSession.SessionStatus.INACTIVE);

        assertThat(session.isCurrentlyActive(LocalDateTime.now())).isFalse();
    }

    @Test
    @DisplayName("isCurrentlyActive: returns false when now is before start time")
    void isCurrentlyActive_beforeStart() {
        FlashSaleSession session = buildSession(
                LocalDateTime.now().plusMinutes(10),
                LocalDateTime.now().plusMinutes(60),
                FlashSaleSession.SessionStatus.ACTIVE);

        assertThat(session.isCurrentlyActive(LocalDateTime.now())).isFalse();
    }

    @Test
    @DisplayName("isCurrentlyActive: returns false when now is at or after end time")
    void isCurrentlyActive_afterEnd() {
        FlashSaleSession session = buildSession(
                LocalDateTime.now().minusMinutes(60),
                LocalDateTime.now().minusSeconds(1),
                FlashSaleSession.SessionStatus.ACTIVE);

        assertThat(session.isCurrentlyActive(LocalDateTime.now())).isFalse();
    }

    @Test
    @DisplayName("isCurrentlyActive: returns false exactly at end time")
    void isCurrentlyActive_exactlyAtEndTime() {
        LocalDateTime endTime = LocalDateTime.now();
        FlashSaleSession session = buildSession(
                endTime.minusHours(1),
                endTime,
                FlashSaleSession.SessionStatus.ACTIVE);

        // 'now.isBefore(endTime)' is false when now == endTime
        assertThat(session.isCurrentlyActive(endTime)).isFalse();
    }
}
