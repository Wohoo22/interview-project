package com.interview.flashsale.infrastructure.persistence;

import com.interview.flashsale.domain.FlashSaleSession;
import com.interview.flashsale.domain.FlashSaleSessionRepository;
import com.interview.flashsale.domain.FlashSaleSession.SessionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface JpaFlashSaleSessionRepository
        extends JpaRepository<FlashSaleSession, Long>, FlashSaleSessionRepository {

    @Override
    @Query("SELECT s FROM FlashSaleSession s WHERE s.status = :status " +
           "AND s.startTime <= :now AND s.endTime > :now")
    List<FlashSaleSession> findActiveSessions(@Param("status") SessionStatus status,
                                              @Param("now") LocalDateTime now);
}
