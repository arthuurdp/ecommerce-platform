package com.arthuurdp.ecommerce.cart.item;

import java.util.List;

import org.springframework.stereotype.Component;

import com.arthuurdp.ecommerce.cart.item.dto.CartItemResponse;
import com.arthuurdp.ecommerce.cart.item.dto.CartResponse;

@Component
public class CartItemMapper {
    public CartItemResponse toResponse(CartItem cartItem) {
        return new CartItemResponse(
            cartItem.getProductId(),
            cartItem.getQuantity()
        );
    }

    public CartResponse toCartResponse(List<CartItem> cartItems) {
        return new CartResponse(cartItems.stream().map(this::toResponse).toList());
    }
} 
