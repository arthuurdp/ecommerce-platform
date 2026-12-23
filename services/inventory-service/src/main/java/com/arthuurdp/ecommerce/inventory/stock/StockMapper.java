package com.arthuurdp.ecommerce.inventory.stock;

import org.springframework.stereotype.Component;

import com.arthuurdp.ecommerce.inventory.stock.dto.StockResponse;

@Component
public class StockMapper {
    public StockResponse toResponse(Stock stock) {
        return new StockResponse(
            stock.getProductId(),
            stock.getAvailable(),
            stock.getReserved(),
            stock.getCreatedAt(),
            stock.getUpdatedAt()
        );
    }
}
