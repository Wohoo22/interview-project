package com.interview.flashsale.infrastructure.persistence;

import com.interview.flashsale.domain.FlashSaleItem;
import com.interview.flashsale.domain.FlashSaleItemRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface JpaFlashSaleItemRepository
        extends JpaRepository<FlashSaleItem, Long>, FlashSaleItemRepository {

    @Override
    @Query("SELECT i FROM FlashSaleItem i JOIN FETCH i.product JOIN FETCH i.session " +
           "WHERE i.session.id IN :sessionIds")
    List<FlashSaleItem> findBySessionIds(@Param("sessionIds") List<Long> sessionIds);

    @Override
    @Modifying
    @Query("UPDATE FlashSaleItem i SET i.soldQuantity = i.soldQuantity + 1 " +
           "WHERE i.id = :itemId AND i.soldQuantity < i.quantity")
    int incrementSoldQuantity(@Param("itemId") Long itemId);
}
