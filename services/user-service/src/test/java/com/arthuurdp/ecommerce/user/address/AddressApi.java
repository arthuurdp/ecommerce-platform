package com.arthuurdp.ecommerce.user.address;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.arthuurdp.ecommerce.user.support.TestTokens;
import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.json.JsonMapper;

public class AddressApi {
    private static final JsonMapper JSON_MAPPER = new JsonMapper();

    private final MockMvc mvc;

    public AddressApi(MockMvc mvc) {
        this.mvc = mvc;
    }

    public ResultActions getAll(UUID userId) throws Exception {
        return mvc.perform(get("/v1/users/me/addresses").header(AUTHORIZATION, TestTokens.customer(userId)));
    }

    public ResultActions getById(UUID userId, String id) throws Exception {
        return mvc.perform(get("/v1/users/me/addresses/{id}", id).header(AUTHORIZATION, TestTokens.customer(userId)));
    }

    public ResultActions create(UUID userId, Map<String, String> address) throws Exception {
        return mvc.perform(post("/v1/users/me/addresses").header(AUTHORIZATION, TestTokens.customer(userId)).contentType(MediaType.APPLICATION_JSON).content(JSON_MAPPER.writeValueAsString(address)));
    }

    public String createAndGetId(UUID userId, Map<String, String> address) throws Exception {
        String response = create(userId, address).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    public ResultActions update(UUID userId, String id, Map<String, String> address) throws Exception {
        return mvc.perform(put("/v1/users/me/addresses/{id}", id).header(AUTHORIZATION, TestTokens.customer(userId)).contentType(MediaType.APPLICATION_JSON).content(JSON_MAPPER.writeValueAsString(address)));
    }

    public ResultActions delete(UUID userId, String id) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.delete("/v1/users/me/addresses/{id}", id).header(AUTHORIZATION, TestTokens.customer(userId)));
    }
}
