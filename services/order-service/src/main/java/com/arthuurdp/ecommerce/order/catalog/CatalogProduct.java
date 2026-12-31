package com.arthuurdp.ecommerce.order.catalog;

import java.util.UUID;

public record CatalogProduct(UUID id, String name, long priceCents) {
}
