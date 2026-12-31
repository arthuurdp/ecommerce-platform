package com.arthuurdp.ecommerce.order;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import com.arthuurdp.ecommerce.order.support.AbstractIntegrationTest;
import com.arthuurdp.ecommerce.order.support.TestTokens;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;

public class SecurityTest extends AbstractIntegrationTest {
    @Autowired
    MockMvc mvc;
    
    @Test
    void everyEndpointRequiresToken() throws Exception {
        mvc.perform(get("/v1/anything")).andExpect(status().isUnauthorized());
        mvc.perform(get("/v1/anything").header(AUTHORIZATION, "Bearer garbage")).andExpect(status().isUnauthorized());
        mvc.perform(get("/v1/anything").header(AUTHORIZATION, TestTokens.customer())).andExpect(status().isNotFound());
        mvc.perform(get("/v1/anything").header(AUTHORIZATION, TestTokens.admin())).andExpect(status().isNotFound());
    }
}