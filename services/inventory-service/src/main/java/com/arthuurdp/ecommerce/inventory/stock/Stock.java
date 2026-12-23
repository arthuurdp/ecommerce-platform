package com.arthuurdp.ecommerce.inventory.stock;

import java.util.UUID;

import com.arthuurdp.ecommerce.inventory.shared.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "stock")
public class Stock extends BaseEntity {
    @Id
    private UUID productId;

    @Column(nullable = false)
    private int available;

    @Column(nullable = false)
    private int reserved;

    protected Stock() {
    }

    public UUID getProductId() {
        return productId;
    }

    public int getAvailable() {
        return available;
    }

    public int getReserved() {
        return reserved;
    }
}
