package com.interview.outbox.domain;

import com.interview.outbox.domain.OutboxEvent.EventStatus;
import java.util.List;

/** Port — outbox event persistence contract. */
public interface OutboxEventRepository {
    List<OutboxEvent> findPendingEvents();
    boolean existsByIdempotencyKey(String idempotencyKey);
    OutboxEvent save(OutboxEvent event);
}
