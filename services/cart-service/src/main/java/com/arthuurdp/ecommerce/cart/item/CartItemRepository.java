package com.arthuurdp.ecommerce.cart.item;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface CartItemRepository extends JpaRepository<CartItem, UUID> {
    List<CartItem> findByUserIdOrderByCreatedAtAscIdAsc(UUID userId);
    Optional<CartItem> findByUserIdAndProductId(UUID userId, UUID productId);
    boolean existsByUserIdAndProductId(UUID userId, UUID productId);
    long countByUserId(UUID userId);
    void deleteByUserId(UUID userId);

    @Transactional
    @Modifying
    @Query(nativeQuery = true, value = """
        insert into cart_items (id, user_id, product_id, quantity) values
        (uuidv7(), :userId, :productId, :quantity) on conflict (user_id, product_id)
        do update set quantity = cart_items.quantity + excluded.quantity, updated_at = now()
        where cart_items.quantity + excluded.quantity <= 99
        """)
    int add(@Param("userId") UUID userId, @Param("productId") UUID productId, @Param("quantity") int quantity);
}
