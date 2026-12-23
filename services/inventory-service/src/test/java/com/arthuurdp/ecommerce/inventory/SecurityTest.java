package com.arthuurdp.ecommerce.inventory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import com.arthuurdp.ecommerce.inventory.support.AbstractIntegrationTest;
import com.arthuurdp.ecommerce.inventory.support.TestTokens;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;

public class SecurityTest extends AbstractIntegrationTest {
    @Autowired
    MockMvc mvc;
    
    @Test
    void writesRequireAdmin() throws Exception {
        mvc.perform(put("/v1/anything")).andExpect(status().isUnauthorized());
        mvc.perform(put("/v1/anything").header(AUTHORIZATION, TestTokens.customer())).andExpect(status().isForbidden());
        mvc.perform(put("/v1/anything").header(AUTHORIZATION, TestTokens.admin())).andExpect(status().isNotFound());
    }
}