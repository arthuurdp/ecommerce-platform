package com.arthuurdp.ecommerce.cart.item;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.arthuurdp.ecommerce.cart.item.dto.AddCartItemRequest;
import com.arthuurdp.ecommerce.cart.item.dto.CartResponse;
import com.arthuurdp.ecommerce.cart.item.dto.UpdateCartItemRequest;
import com.arthuurdp.ecommerce.cart.security.CurrentUser;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/v1/cart")
public class CartItemController {
    private final CartItemService cartItemService;
    private final CartItemMapper cartItemMapper;

    public CartItemController(CartItemService cartItemService, CartItemMapper cartItemMapper) {
        this.cartItemService = cartItemService;
        this.cartItemMapper = cartItemMapper;
    }

    @GetMapping
    public ResponseEntity<CartResponse> getCart(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(cartOf(CurrentUser.id(jwt)));
    }

    @PostMapping("/items")
    public ResponseEntity<CartResponse> addItem(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AddCartItemRequest request) {
        UUID userId = CurrentUser.id(jwt);
        cartItemService.addItem(userId, request);
        return ResponseEntity.ok(cartOf(userId));
    }

    @PatchMapping("/items/{productId}")
    public ResponseEntity<CartResponse> updateItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID productId, @Valid @RequestBody UpdateCartItemRequest request) {
        UUID userId = CurrentUser.id(jwt);
        cartItemService.updateItem(userId, productId, request);
        return ResponseEntity.ok(cartOf(userId));
    }

    @DeleteMapping("/items/{productId}")
    public ResponseEntity<Void> removeItem(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID productId) {
        cartItemService.removeItem(CurrentUser.id(jwt), productId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping
    public ResponseEntity<Void> clear(@AuthenticationPrincipal Jwt jwt) {
        cartItemService.clear(CurrentUser.id(jwt));
        return ResponseEntity.noContent().build();
    }

    private CartResponse cartOf(UUID userId) {
        return cartItemMapper.toCartResponse(cartItemService.getAll(userId));
    }
}
