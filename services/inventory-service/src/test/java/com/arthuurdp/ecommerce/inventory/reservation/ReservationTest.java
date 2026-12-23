package com.arthuurdp.ecommerce.inventory.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.arthuurdp.ecommerce.inventory.shared.exceptions.InsufficientStockException;
import com.arthuurdp.ecommerce.inventory.stock.Stock;
import com.arthuurdp.ecommerce.inventory.stock.StockRepository;
import com.arthuurdp.ecommerce.inventory.stock.StockService;
import com.arthuurdp.ecommerce.inventory.stock.dto.SetStockRequest;
import com.arthuurdp.ecommerce.inventory.support.AbstractIntegrationTest;

class ReservationTest extends AbstractIntegrationTest {
    @Autowired
    ReservationService reservationService;

    @Autowired
    StockService stockService;

    @Autowired
    StockRepository stockRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    UUID productA;
    UUID productB;
    UUID orderId;

    @BeforeEach
    void setUp() {
        productA = UUID.randomUUID();
        productB = UUID.randomUUID();
        orderId = UUID.randomUUID();
        stockService.setAvailable(productA, new SetStockRequest(10));
        stockService.setAvailable(productB, new SetStockRequest(5));
    }

    @Test
    void reserveMovesUnitsFromAvailableToReserved() {
        reservationService.reserve(orderId, List.of(new ReservationLine(productA, 3), new ReservationLine(productB, 2)));

        assertStock(productA, 7, 3);
        assertStock(productB, 3, 2);
        assertThat(statusesOf(orderId)).containsExactly("RESERVED", "RESERVED");
    }

    @Test
    void reserveIsAllOrNothing() {
        stockService.setAvailable(productB, new SetStockRequest(1));

        assertThatThrownBy(() -> reservationService.reserve(orderId, List.of(new ReservationLine(productA, 3), new ReservationLine(productB, 2))))
                .isInstanceOfSatisfying(InsufficientStockException.class, e -> assertThat(e.getProductId()).isEqualTo(productB));

        assertStock(productA, 10, 0);
        assertStock(productB, 1, 0);
        assertThat(statusesOf(orderId)).isEmpty();
    }

    @Test
    void unknownProductCannotBeReserved() {
        UUID unknown = UUID.randomUUID();

        assertThatThrownBy(() -> reservationService.reserve(orderId, List.of(new ReservationLine(unknown, 1))))
                .isInstanceOfSatisfying(InsufficientStockException.class, e -> assertThat(e.getProductId()).isEqualTo(unknown));

        assertThat(statusesOf(orderId)).isEmpty();
    }

    @Test
    void reservingSameOrderTwiceChangesNothing() {
        reservationService.reserve(orderId, List.of(new ReservationLine(productA, 3)));
        reservationService.reserve(orderId, List.of(new ReservationLine(productA, 3)));

        assertStock(productA, 7, 3);
        assertThat(statusesOf(orderId)).containsExactly("RESERVED");
    }

    @Test
    void rejectsInvalidLines() {
        assertThatThrownBy(() -> reservationService.reserve(orderId, List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> reservationService.reserve(orderId, List.of(new ReservationLine(productA, 0)))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> reservationService.reserve(orderId, List.of(new ReservationLine(productA, -1)))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> reservationService.reserve(orderId, List.of(new ReservationLine(productA, 1), new ReservationLine(productA, 2)))).isInstanceOf(IllegalArgumentException.class);

        assertStock(productA, 10, 0);
        assertThat(statusesOf(orderId)).isEmpty();
    }

    @Test
    void releaseReturnsUnits() {
        reservationService.reserve(orderId, List.of(new ReservationLine(productA, 3)));

        reservationService.release(orderId);

        assertStock(productA, 10, 0);
        assertThat(statusesOf(orderId)).containsExactly("RELEASED");

        reservationService.release(orderId);

        assertStock(productA, 10, 0);
        assertThat(statusesOf(orderId)).containsExactly("RELEASED");
    }

    @Test
    void commitRemovesReservedUnits() {
        reservationService.reserve(orderId, List.of(new ReservationLine(productA, 3)));

        reservationService.commit(orderId);

        assertStock(productA, 7, 0);
        assertThat(statusesOf(orderId)).containsExactly("COMMITTED");

        reservationService.commit(orderId);
        reservationService.release(orderId);

        assertStock(productA, 7, 0);
        assertThat(statusesOf(orderId)).containsExactly("COMMITTED");
    }

    @Test
    void releaseOrCommitUnknownOrderDoesNothing() {
        reservationService.release(orderId);
        reservationService.commit(orderId);

        assertStock(productA, 10, 0);
        assertStock(productB, 5, 0);
        assertThat(statusesOf(orderId)).isEmpty();
    }

    private void assertStock(UUID productId, int available, int reserved) {
        Stock stock = stockRepository.findById(productId).orElseThrow();
        assertThat(stock.getAvailable()).as("available").isEqualTo(available);
        assertThat(stock.getReserved()).as("reserved").isEqualTo(reserved);
    }

    private List<String> statusesOf(UUID orderId) {
        return jdbcTemplate.queryForList("select status from reservations where order_id = ? order by product_id", String.class, orderId);
    }
}
