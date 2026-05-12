package com.interview.outbox.infrastructure.persistence;

import com.interview.outbox.domain.OutboxEvent;
import com.interview.outbox.domain.OutboxEvent.EventStatus;
import com.interview.outbox.domain.OutboxEventRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface JpaOutboxEventRepository extends JpaRepository<OutboxEvent, Long>, OutboxEventRepository {

    @Override
    @Query("SELECT e FROM OutboxEvent e WHERE e.status = 'PENDING' ORDER BY e.createdAt ASC LIMIT 100")
    List<OutboxEvent> findPendingEvents();

    @Override
    boolean existsByIdempotencyKey(String idempotencyKey);
}
