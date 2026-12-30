package com.arthuurdp.ecommerce.cart.item;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.arthuurdp.ecommerce.cart.support.TestTokens;

public class CartApi {
    private final MockMvc mvc;

    public CartApi(MockMvc mvc) {
        this.mvc = mvc;
    }

    public ResultActions get(UUID userId) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get("/v1/cart").header(AUTHORIZATION, TestTokens.customer(userId)));
    }

    public ResultActions add(UUID userId, UUID productId, int quantity) throws Exception {
        return addFromJson(userId, """
                {"productId": "%s", "quantity": %d}
                """.formatted(productId, quantity));
    }

    public ResultActions addFromJson(UUID userId, String json) throws Exception {
        return mvc.perform(post("/v1/cart/items").header(AUTHORIZATION, TestTokens.customer(userId)).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    public ResultActions update(UUID userId, UUID productId, int quantity) throws Exception {
        return updateFromJson(userId, productId, """
                {"quantity": %d}
                """.formatted(quantity));
    }

    public ResultActions updateFromJson(UUID userId, UUID productId, String json) throws Exception {
        return mvc.perform(patch("/v1/cart/items/{productId}", productId).header(AUTHORIZATION, TestTokens.customer(userId)).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    public ResultActions remove(UUID userId, UUID productId) throws Exception {
        return mvc.perform(delete("/v1/cart/items/{productId}", productId).header(AUTHORIZATION, TestTokens.customer(userId)));
    }

    public ResultActions clear(UUID userId) throws Exception {
        return mvc.perform(delete("/v1/cart").header(AUTHORIZATION, TestTokens.customer(userId)));
    }
}
