package com.interview.flashsale.infrastructure.persistence;

import com.interview.flashsale.domain.FlashSaleOrder;
import com.interview.flashsale.domain.FlashSaleOrderRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface JpaFlashSaleOrderRepository
        extends JpaRepository<FlashSaleOrder, Long>, FlashSaleOrderRepository {

    @Override
    @Query("SELECT COUNT(o) > 0 FROM FlashSaleOrder o " +
           "WHERE o.user.id = :userId AND o.createdAt >= :startOfDay AND o.createdAt < :endOfDay")
    boolean existsByUserIdAndCreatedAtBetween(@Param("userId") Long userId,
                                              @Param("startOfDay") LocalDateTime startOfDay,
                                              @Param("endOfDay") LocalDateTime endOfDay);

    @Override
    boolean existsByIdempotencyKey(String idempotencyKey);
}
