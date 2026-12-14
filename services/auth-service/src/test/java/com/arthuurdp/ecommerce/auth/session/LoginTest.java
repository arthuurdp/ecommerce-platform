package com.arthuurdp.ecommerce.auth.session;

import com.arthuurdp.ecommerce.auth.support.AbstractIntegrationTest;
import com.arthuurdp.ecommerce.auth.support.AuthApi;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LoginTest extends AbstractIntegrationTest {
    @Autowired
    MockMvc mvc;

    AuthApi api;

    @BeforeEach
    void setUp() throws Exception {
        api = new AuthApi(mvc);
        api.register("alice@example.com", "correct-horse-1").andExpect(status().isCreated());
    }

    @Test
    void loginReturnsBearerTokens() throws Exception {
        api.login("alice@example.com", "correct-horse-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.accessToken").value(not(emptyString())))
                .andExpect(jsonPath("$.refreshToken").value(not(emptyString())));
    }

    @Test
    void loginAcceptsEmailInAnyCase() throws Exception {
        api.login(" ALICE@example.com ", "correct-horse-1").andExpect(status().isOk());
    }

    @Test
    void malformedEmailIs400() throws Exception {
        api.login("a\\u0000b", "correct-horse-1").andExpect(status().isBadRequest());
        api.login("a\\u0000b@example.com", "correct-horse-1").andExpect(status().isBadRequest());
        api.login("\\\"a\\u0000b\\\"@example.com", "correct-horse-1").andExpect(status().isBadRequest());
    }

    @Test
    void wrongPasswordAndUnknownEmailLookIdentical() throws Exception {
        String wrongPassword = api.login("alice@example.com", "wrong-password-1")
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        String unknownEmail = api.login("nobody@example.com", "correct-horse-1")
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        assertThat((String) JsonPath.read(wrongPassword, "$.title")).isEqualTo("Invalid email or password");
        assertThat((String) JsonPath.read(unknownEmail, "$.title")).isEqualTo("Invalid email or password");
        assertThat((String) JsonPath.read(unknownEmail, "$.detail")).isEqualTo(JsonPath.read(wrongPassword, "$.detail"));
    }
}
