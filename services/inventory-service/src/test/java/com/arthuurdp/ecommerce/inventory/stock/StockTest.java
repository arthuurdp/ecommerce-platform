package com.arthuurdp.ecommerce.inventory.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.arthuurdp.ecommerce.inventory.support.AbstractIntegrationTest;
import com.arthuurdp.ecommerce.inventory.support.TestTokens;

class StockTest extends AbstractIntegrationTest {
    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbcTemplate;

    StockApi stockApi;

    String productId;

    @BeforeEach
    void setUp() {
        stockApi = new StockApi(mvc);
        productId = UUID.randomUUID().toString();
    }

    @Test
    void adminSetsStockAndAnyoneReadsIt() throws Exception {
        stockApi.set(productId, 10)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(productId))
                .andExpect(jsonPath("$.available").value(10))
                .andExpect(jsonPath("$.reserved").value(0))
                .andExpect(jsonPath("$.updatedAt").isString());

        mvc.perform(get("/v1/inventory/{productId}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(productId))
                .andExpect(jsonPath("$.available").value(10))
                .andExpect(jsonPath("$.reserved").value(0));
    }

    @Test
    void settingAgainReplacesAvailable() throws Exception {
        stockApi.set(productId, 10).andExpect(status().isOk());
        stockApi.set(productId, 3).andExpect(status().isOk()).andExpect(jsonPath("$.available").value(3));

        mvc.perform(get("/v1/inventory/{productId}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(3));

        assertThat(jdbcTemplate.queryForObject("select count(*) from stock", Integer.class)).isEqualTo(1);
    }

    @Test
    void zeroIsAllowed() throws Exception {
        stockApi.set(productId, 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(0));
    }

    @Test
    void rejectsInvalidAvailable() throws Exception {
        stockApi.setFromJson(productId, "{\"available\": -1}").andExpect(status().isBadRequest());
        stockApi.setFromJson(productId, "{\"available\": 1000001}").andExpect(status().isBadRequest());
        stockApi.setFromJson(productId, "{\"available\": 1.5}").andExpect(status().isBadRequest());
        stockApi.setFromJson(productId, "{\"available\": 2147483648}").andExpect(status().isBadRequest());
        stockApi.setFromJson(productId, "{\"available\": \"ten\"}").andExpect(status().isBadRequest());
        stockApi.setFromJson(productId, "{}").andExpect(status().isBadRequest());

        mvc.perform(get("/v1/inventory/{productId}", productId)).andExpect(status().isNotFound());
    }

    @Test
    void unknownProductIs404() throws Exception {
        mvc.perform(get("/v1/inventory/{productId}", productId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Stock not found"));
    }

    @Test
    void malformedIdIs400() throws Exception {
        mvc.perform(get("/v1/inventory/abc")).andExpect(status().isBadRequest());
        stockApi.set("abc", 10).andExpect(status().isBadRequest());
    }

    @Test
    void onlyAdminsSetStock() throws Exception {
        String body = "{\"available\": 10}";

        mvc.perform(put("/v1/inventory/{productId}", productId).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/v1/inventory/{productId}", productId).header(AUTHORIZATION, TestTokens.customer()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        mvc.perform(get("/v1/inventory/{productId}", productId)).andExpect(status().isNotFound());
    }

    @Test
    void readingIgnoresInvalidToken() throws Exception {
        stockApi.set(productId, 5).andExpect(status().isOk());

        mvc.perform(get("/v1/inventory/{productId}", productId).header(AUTHORIZATION, "Bearer garbage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(5));
    }
}
