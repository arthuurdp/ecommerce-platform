package com.arthuurdp.ecommerce.inventory.reservation;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {
    boolean existsByOrderId(UUID orderId);
    
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Reservation> findByOrderIdOrderByProductId(UUID orderId);
}