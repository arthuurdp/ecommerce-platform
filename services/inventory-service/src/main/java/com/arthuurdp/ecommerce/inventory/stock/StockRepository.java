package com.arthuurdp.ecommerce.inventory.stock;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface StockRepository extends JpaRepository<Stock, UUID> {
    @Modifying(clearAutomatically = true)
    @Query(nativeQuery = true, value = """
        insert into stock(product_id, available) values (:productId, :available)
        on conflict (product_id) do update set available = excluded.available, updated_at = now()
        """)
    void upsertAvailable(@Param("productId") UUID productId, @Param("available") int available);

    @Modifying
    @Query("""
        update Stock s set s.available = s.available - :quantity,
        s.reserved = s.reserved + :quantity, s.updatedAt = CURRENT_TIMESTAMP
        where s.productId = :productId and s.available >= :quantity
        """)
    int reserve(@Param("productId") UUID productId, @Param("quantity") int quantity);

    @Modifying
    @Query("""
        update Stock s set s.available = s.available + :quantity,
        s.reserved = s.reserved - :quantity, s.updatedAt = CURRENT_TIMESTAMP
        where s.productId = :productId and s.reserved >= :quantity
        """)
    int release(@Param("productId") UUID productId, @Param("quantity") int quantity);
    
    @Modifying
    @Query("""
        update Stock s set s.reserved = s.reserved - :quantity, s.updatedAt = CURRENT_TIMESTAMP
        where s.productId = :productId and s.reserved >= :quantity
        """)
    int commit(@Param("productId") UUID productId, @Param("quantity") int quantity);

    @Modifying
    @Query(nativeQuery = true, value = """
        insert into stock (product_id, available) values (:productId, 0) on conflict do nothing
        """)
    void insertIfMissing(@Param("productId") UUID productId);
}