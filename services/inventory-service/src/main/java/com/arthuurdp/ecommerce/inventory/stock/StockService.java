package com.arthuurdp.ecommerce.inventory.stock;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.arthuurdp.ecommerce.inventory.shared.exceptions.ResourceNotFoundException;
import com.arthuurdp.ecommerce.inventory.stock.dto.SetStockRequest;

@Service
public class StockService {
    private final StockRepository stockRepository;

    public StockService(StockRepository stockRepository) {
        this.stockRepository = stockRepository;
    }

    public Stock getByProductId(UUID productId) {
        return stockRepository.findById(productId).orElseThrow(() -> new ResourceNotFoundException("Stock", "productId", productId));
    }

    @Transactional
    public Stock setAvailable(UUID productId, SetStockRequest request) {
        stockRepository.upsertAvailable(productId, request.available());
        return getByProductId(productId);
    }

    @Transactional
    public void createIfMissing(UUID productId) {
        stockRepository.insertIfMissing(productId);
    }
}
