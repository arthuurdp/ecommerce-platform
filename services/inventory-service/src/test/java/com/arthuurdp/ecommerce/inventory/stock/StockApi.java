package com.arthuurdp.ecommerce.inventory.stock;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.arthuurdp.ecommerce.inventory.support.TestTokens;

public class StockApi {
    private final MockMvc mockMvc;

    public StockApi(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    public ResultActions set(String productId, int available) throws Exception {
        return setFromJson(productId, """
                {"available": %d}
                """.formatted(available));
    }

    public ResultActions setFromJson(String productId, String json) throws Exception {
        return mockMvc.perform(put("/v1/inventory/{productId}", productId).header(AUTHORIZATION, TestTokens.admin()).contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
