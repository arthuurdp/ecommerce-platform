package com.arthuurdp.ecommerce.catalog.category;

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

public class CategoryApi {
    private final MockMvc mvc;

    public CategoryApi(MockMvc mvc) {
        this.mvc = mvc;
    }

    public ResultActions create(String name) throws Exception {
        return mvc.perform(post("/v1/categories").header(AUTHORIZATION, TestTokens.admin()).contentType(MediaType.APPLICATION_JSON).content(nameJson(name)));
    }

    public String createAndGetId(String name) throws Exception {
        String response = create(name).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    public ResultActions rename(String id, String name) throws Exception {
        return mvc.perform(put("/v1/categories/{id}", id).header(AUTHORIZATION, TestTokens.admin()).contentType(MediaType.APPLICATION_JSON).content(nameJson(name)));
    }

    public ResultActions activate(String id) throws Exception {
        return mvc.perform(patch("/v1/categories/{id}/activate", id).header(AUTHORIZATION, TestTokens.admin()));
    }

    public ResultActions deactivate(String id) throws Exception {
        return mvc.perform(patch("/v1/categories/{id}/deactivate", id).header(AUTHORIZATION, TestTokens.admin()));
    }

    private static String nameJson(String name) {
        return """
                {"name": "%s"}
                """.formatted(name);
    }
}
