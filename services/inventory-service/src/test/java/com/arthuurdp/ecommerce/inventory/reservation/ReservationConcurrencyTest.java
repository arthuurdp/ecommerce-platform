package com.arthuurdp.ecommerce.inventory.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.arthuurdp.ecommerce.inventory.stock.Stock;
import com.arthuurdp.ecommerce.inventory.stock.StockRepository;
import com.arthuurdp.ecommerce.inventory.stock.StockService;
import com.arthuurdp.ecommerce.inventory.stock.dto.SetStockRequest;
import com.arthuurdp.ecommerce.inventory.support.AbstractIntegrationTest;

class ReservationConcurrencyTest extends AbstractIntegrationTest {
    @Autowired
    ReservationService reservationService;

    @Autowired
    ReservationRepository reservationRepository;

    @Autowired
    StockService stockService;

    @Autowired
    StockRepository stockRepository;

    UUID productA;
    UUID productB;

    @BeforeEach
    void setUp() {
        productA = UUID.randomUUID();
        productB = UUID.randomUUID();
    }

    @Test
    void lastUnitGoesToExactlyOneOrder() throws Exception {
        stockService.setAvailable(productA, new SetStockRequest(1));

        Map<String, Integer> outcomes = runAtOnce(ordersFor(20, List.of(new ReservationLine(productA, 1))));

        assertThat(outcomes).isEqualTo(Map.of("ok", 1, "InsufficientStockException", 19));
        assertStock(productA, 0, 1);
        assertThat(reservationRepository.count()).isEqualTo(1);
    }

    @Test
    void manyOrdersNeverOversell() throws Exception {
        stockService.setAvailable(productA, new SetStockRequest(50));

        Map<String, Integer> outcomes = runAtOnce(ordersFor(100, List.of(new ReservationLine(productA, 1))));

        assertThat(outcomes).isEqualTo(Map.of("ok", 50, "InsufficientStockException", 50));
        assertStock(productA, 0, 50);
        assertThat(reservationRepository.count()).isEqualTo(50);
    }

    @Test
    void oppositeOrderReservationsDoNotDeadlock() throws Exception {
        stockService.setAvailable(productA, new SetStockRequest(1000));
        stockService.setAvailable(productB, new SetStockRequest(1000));
        ReservationLine lineA = new ReservationLine(productA, 1);
        ReservationLine lineB = new ReservationLine(productB, 1);
        List<Runnable> orders = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            orders.addAll(ordersFor(1, List.of(lineA, lineB)));
            orders.addAll(ordersFor(1, List.of(lineB, lineA)));
        }

        Map<String, Integer> outcomes = runAtOnce(orders);

        assertThat(outcomes).isEqualTo(Map.of("ok", 40));
        assertStock(productA, 960, 40);
        assertStock(productB, 960, 40);
    }

    private List<Runnable> ordersFor(int count, List<ReservationLine> lines) {
        List<Runnable> orders = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            orders.add(() -> reservationService.reserve(UUID.randomUUID(), lines));
        }
        return orders;
    }

    private Map<String, Integer> runAtOnce(List<Runnable> tasks) throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(20);
        CountDownLatch start = new CountDownLatch(1);
        Map<String, Integer> outcomes = new ConcurrentHashMap<>();
        for (Runnable task : tasks) {
            executor.submit(() -> {
                try {
                    start.await();
                    task.run();
                    outcomes.merge("ok", 1, Integer::sum);
                } catch (Exception e) {
                    outcomes.merge(e.getClass().getSimpleName(), 1, Integer::sum);
                }
            });
        }
        start.countDown();
        executor.shutdown();
        assertThat(executor.awaitTermination(60, TimeUnit.SECONDS)).as("all orders finished").isTrue();
        return outcomes;
    }

    private void assertStock(UUID productId, int available, int reserved) {
        Stock stock = stockRepository.findById(productId).orElseThrow();
        assertThat(stock.getAvailable()).as("available").isEqualTo(available);
        assertThat(stock.getReserved()).as("reserved").isEqualTo(reserved);
    }
}
