package com.arthuurdp.ecommerce.auth.session;

import com.arthuurdp.ecommerce.auth.support.AbstractIntegrationTest;
import com.arthuurdp.ecommerce.auth.support.AuthApi.Tokens;
import com.arthuurdp.ecommerce.auth.support.AuthApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RefreshTest extends AbstractIntegrationTest {
    @Autowired
    MockMvc mvc;

    AuthApi api;
    Tokens first;

    @BeforeEach
    void setUp() throws Exception {
        api = new AuthApi(mvc);
        first = api.registerAndLogin("alice@example.com", "correct-horse-1");
    }

    @Test
    void refreshRotatesTokens() throws Exception {
        Tokens second = AuthApi.tokensFrom(api.refresh(first.refreshToken()).andExpect(status().isOk()));

        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        api.refresh(first.refreshToken()).andExpect(status().isUnauthorized());
    }

    @Test
    void reuseOfRotatedTokenRevokesFamily() throws Exception {
        Tokens second = AuthApi.tokensFrom(api.refresh(first.refreshToken()).andExpect(status().isOk()));

        api.refresh(first.refreshToken()).andExpect(status().isUnauthorized());
        api.refresh(second.refreshToken()).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesRefreshToken() throws Exception {
        api.logout(first.refreshToken()).andExpect(status().isNoContent());

        api.refresh(first.refreshToken()).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshIgnoresInvalidAuthorizationHeader() throws Exception {
        api.refresh(first.refreshToken(), "Bearer garbage").andExpect(status().isOk());
    }

    @Test
    void garbageRefreshTokenIs401() throws Exception {
        api.refresh("not-a-token").andExpect(status().isUnauthorized());
    }
}
