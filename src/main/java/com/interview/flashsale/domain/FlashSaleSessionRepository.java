package com.interview.flashsale.domain;

import com.interview.flashsale.domain.FlashSaleSession.SessionStatus;
import java.time.LocalDateTime;
import java.util.List;

/** Port — flash sale session persistence contract. */
public interface FlashSaleSessionRepository {
    List<FlashSaleSession> findActiveSessions(SessionStatus status, LocalDateTime now);
}
