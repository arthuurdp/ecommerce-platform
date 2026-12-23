package com.arthuurdp.ecommerce.inventory.reservation;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.arthuurdp.ecommerce.inventory.shared.exceptions.InsufficientStockException;
import com.arthuurdp.ecommerce.inventory.stock.StockRepository;

@Service
public class ReservationService {
    private final ReservationRepository reservationRepository;
    private final StockRepository stockRepository;

    public ReservationService(ReservationRepository reservationRepository, StockRepository stockRepository) {
        this.reservationRepository = reservationRepository;
        this.stockRepository = stockRepository;
    }

    @Transactional
    public void reserve(UUID orderId, List<ReservationLine> lines) {
        if (reservationRepository.existsByOrderId(orderId)) return;
        if (lines.isEmpty()) throw new IllegalArgumentException("Order has no lines");
        if (lines.stream().anyMatch(line -> line.quantity() <= 0)) throw new IllegalArgumentException("Quantity must be positive");
        if (lines.stream().map(ReservationLine::productId).distinct().count() != lines.size()) throw new IllegalArgumentException("A product appeared twice");

        for (ReservationLine line : lines.stream().sorted(Comparator.comparing(ReservationLine::productId)).toList()) {
            if (stockRepository.reserve(line.productId(), line.quantity()) == 0) throw new InsufficientStockException(line.productId());
            reservationRepository.save(new Reservation(orderId, line.productId(), line.quantity()));
        }
    }

    @Transactional
    public void release(UUID orderId) {
        for (Reservation reservation : reservationRepository.findByOrderIdOrderByProductId(orderId)) {
            if (reservation.getStatus() != ReservationStatus.RESERVED) continue;
            if (stockRepository.release(reservation.getProductId(), reservation.getQuantity()) == 0) throw new IllegalStateException("Stock does not match reservation: " + reservation.getId());
            reservation.setStatus(ReservationStatus.RELEASED);
            reservationRepository.save(reservation);
        }
    }

    @Transactional
    public void commit(UUID orderId) {
        for (Reservation reservation : reservationRepository.findByOrderIdOrderByProductId(orderId)) {
            if (reservation.getStatus() != ReservationStatus.RESERVED) continue;
            if (stockRepository.commit(reservation.getProductId(), reservation.getQuantity()) == 0) throw new IllegalStateException("Stock does not match reservation: " + reservation.getId());
            reservation.setStatus(ReservationStatus.COMMITTED);
            reservationRepository.save(reservation);
        }
    }
}
