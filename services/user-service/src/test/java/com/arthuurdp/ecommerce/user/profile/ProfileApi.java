package com.arthuurdp.ecommerce.user.profile;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.arthuurdp.ecommerce.user.support.TestTokens;

public class ProfileApi {
    private final MockMvc mockMvc;

    public ProfileApi(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    public ResultActions get(UUID userId) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.get("/v1/users/me").header(AUTHORIZATION, TestTokens.customer(userId)));
    }

    public ResultActions update(UUID userId, String json) throws Exception {
        return mockMvc.perform(put("/v1/users/me").header(AUTHORIZATION, TestTokens.customer(userId)).contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
