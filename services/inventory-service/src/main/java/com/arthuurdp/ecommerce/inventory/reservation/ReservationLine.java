package com.arthuurdp.ecommerce.inventory.reservation;

import java.util.UUID;

public record ReservationLine(UUID productId, int quantity) {
}
