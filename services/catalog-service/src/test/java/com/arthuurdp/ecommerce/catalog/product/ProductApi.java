package com.arthuurdp.ecommerce.catalog.product;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.arthuurdp.ecommerce.catalog.support.TestTokens;
import com.jayway.jsonpath.JsonPath;

public class ProductApi {
    private final MockMvc mvc;

    public ProductApi(MockMvc mvc) {
        this.mvc = mvc;
    }

    public ResultActions create(String categoryId, String name, long priceCents) throws Exception {
        return createFromJson("""
                {"categoryId": "%s", "name": "%s", "description": "A description", "priceCents": %d}
                """.formatted(categoryId, name, priceCents));
    }

    public String createAndGetId(String categoryId, String name, long priceCents) throws Exception {
        String response = create(categoryId, name, priceCents).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    public ResultActions update(String id, String categoryId, String name, long priceCents) throws Exception {
        return updateFromJson(id, """
                {"categoryId": "%s", "name": "%s", "description": "A description", "priceCents": %d}
                """.formatted(categoryId, name, priceCents));
    }

    public ResultActions activate(String id) throws Exception {
        return mvc.perform(patch("/v1/products/{id}/activate", id).header(AUTHORIZATION, TestTokens.admin()));
    }

    public ResultActions deactivate(String id) throws Exception {
        return mvc.perform(patch("/v1/products/{id}/deactivate", id).header(AUTHORIZATION, TestTokens.admin()));
    }

    public ResultActions createFromJson(String json) throws Exception {
        return mvc.perform(post("/v1/products").header(AUTHORIZATION, TestTokens.admin()).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    public ResultActions updateFromJson(String id, String json) throws Exception {
        return mvc.perform(put("/v1/products/{id}", id).header(AUTHORIZATION, TestTokens.admin()).contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
