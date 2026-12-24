package com.arthuurdp.ecommerce.inventory.stock.event;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.arthuurdp.ecommerce.inventory.event.ProcessedEventRepository;
import com.arthuurdp.ecommerce.inventory.stock.StockService;

@Component
public class ProductCreatedHandler {
    private final StockService stockService;
    private final ProcessedEventRepository processedEventRepository;

    public ProductCreatedHandler(StockService stockService, ProcessedEventRepository processedEventRepository) {
        this.stockService = stockService;
        this.processedEventRepository = processedEventRepository;
    }

    @Transactional
    public void handle(UUID eventId, ProductCreated event) {
        if (!processedEventRepository.markProcessed(eventId)) return;
        stockService.createIfMissing(event.productId());
    }
}
