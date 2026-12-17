package com.arthuurdp.ecommerce.catalog.support;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

public class CatalogApi {
    private final MockMvc mvc;

    public CatalogApi(MockMvc mvc) {
        this.mvc = mvc;
    }

    public ResultActions createCategory(String name) throws Exception {
        return mvc.perform(post("/v1/categories").header(AUTHORIZATION, TestTokens.admin()).contentType(MediaType.APPLICATION_JSON).content(nameJson(name)));
    }

    public String createCategoryAndGetId(String name) throws Exception {
        String response = createCategory(name).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    public ResultActions renameCategory(String id, String name) throws Exception {
        return mvc.perform(put("/v1/categories/{id}", id).header(AUTHORIZATION, TestTokens.admin()).contentType(MediaType.APPLICATION_JSON).content(nameJson(name)));
    }

    public ResultActions activateCategory(String id) throws Exception {
        return mvc.perform(patch("/v1/categories/{id}/activate", id).header(AUTHORIZATION, TestTokens.admin()));
    }

    public ResultActions deactivateCategory(String id) throws Exception {
        return mvc.perform(patch("/v1/categories/{id}/deactivate", id).header(AUTHORIZATION, TestTokens.admin()));
    }

    private static String nameJson(String name) {
        return """
                {"name": "%s"}
                """.formatted(name);
    }
}
