package com.arthuurdp.ecommerce.inventory.stock;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.arthuurdp.ecommerce.inventory.stock.dto.SetStockRequest;
import com.arthuurdp.ecommerce.inventory.stock.dto.StockResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/v1/inventory")
public class StockController {
    private final StockService stockService;
    private final StockMapper stockMapper;

    public StockController(StockService stockService, StockMapper stockMapper) {
        this.stockService = stockService;
        this.stockMapper = stockMapper;
    }

    @GetMapping("/{productId}")
    public ResponseEntity<StockResponse> getByProductId(@PathVariable UUID productId) {
        return ResponseEntity.ok(stockMapper.toResponse(stockService.getByProductId(productId)));
    }

    @PutMapping("/{productId}")
    public ResponseEntity<StockResponse> setAvailable(@PathVariable UUID productId, @Valid @RequestBody SetStockRequest request) {
        return ResponseEntity.ok(stockMapper.toResponse(stockService.setAvailable(productId, request)));
    }
}
