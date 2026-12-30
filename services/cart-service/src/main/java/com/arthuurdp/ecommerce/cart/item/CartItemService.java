package com.arthuurdp.ecommerce.cart.item;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.arthuurdp.ecommerce.cart.catalog.CatalogClient;
import com.arthuurdp.ecommerce.cart.item.dto.AddCartItemRequest;
import com.arthuurdp.ecommerce.cart.item.dto.UpdateCartItemRequest;
import com.arthuurdp.ecommerce.cart.shared.exceptions.CartLimitException;
import com.arthuurdp.ecommerce.cart.shared.exceptions.ResourceNotFoundException;
import com.arthuurdp.ecommerce.cart.shared.exceptions.UnknownProductException;

@Service
public class CartItemService {
    private static final int MAX_PRODUCTS = 50;

    private final CartItemRepository cartItemRepository;
    private final CatalogClient catalogClient;

    public CartItemService(CartItemRepository cartItemRepository, CatalogClient catalogClient) {
        this.cartItemRepository = cartItemRepository;
        this.catalogClient = catalogClient;
    }

    public List<CartItem> getAll(UUID userId) {
        return cartItemRepository.findByUserIdOrderByCreatedAtAscIdAsc(userId);
    }

    public CartItem getById(UUID userId, UUID productId) {
        return cartItemRepository.findByUserIdAndProductId(userId, productId).orElseThrow(() -> new ResourceNotFoundException("Cart item", "productId", productId));
    }

    public void addItem(UUID userId, AddCartItemRequest request) {
        if (!catalogClient.productExists(request.productId())) throw new UnknownProductException(request.productId());
        if (!cartItemRepository.existsByUserIdAndProductId(userId, request.productId()) && cartItemRepository.countByUserId(userId) >= MAX_PRODUCTS) throw new CartLimitException("Cart is full", "A cart can have at most " + MAX_PRODUCTS + " different products");
        if (cartItemRepository.add(userId, request.productId(), request.quantity()) == 0) throw new CartLimitException("Quantity limit reached", "A cart can have at most 99 units of a product");
    }

    @Transactional
    public void updateItem(UUID userId, UUID productId, UpdateCartItemRequest request) {
        CartItem cartItem = getById(userId, productId);
        cartItem.setQuantity(request.quantity());
        cartItemRepository.save(cartItem);
    }

    @Transactional
    public void removeItem(UUID userId, UUID productId) {
        cartItemRepository.delete(getById(userId, productId));
    }

    @Transactional
    public void clear(UUID userId) {
        cartItemRepository.deleteByUserId(userId);
    }
}
