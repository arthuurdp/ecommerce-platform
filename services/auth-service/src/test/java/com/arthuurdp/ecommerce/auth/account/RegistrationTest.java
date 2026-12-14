package com.arthuurdp.ecommerce.auth.account;

import com.arthuurdp.ecommerce.auth.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RegistrationTest extends AbstractIntegrationTest {
    @Autowired
    MockMvc mvc;

    @Autowired
    AccountRepository accounts;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Test
    void registersCustomerAndNeverReturnsPassword() throws Exception {
        register("alice@example.com", "correct-horse-1")
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        Account stored = accounts.findByEmail("alice@example.com").orElseThrow();
        assertThat(stored.getPasswordHash()).isNotEqualTo("correct-horse-1");
        assertThat(passwordEncoder.matches("correct-horse-1", stored.getPasswordHash())).isTrue();
    }

    @Test
    void emailIsNormalizedAndDuplicatesRejected() throws Exception {
        register(" Alice@Example.com ", "correct-horse-1")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("alice@example.com"));

        register("alice@example.com", "another-pass-2")
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Email already registered"));
    }

    @Test
    void rejectsInvalidInput() throws Exception {
        register("not-an-email", "correct-horse-1").andExpect(status().isBadRequest());
        register("\\\"a\\u0000b\\\"@example.com", "correct-horse-1").andExpect(status().isBadRequest());
        register("bob@example.com", "short").andExpect(status().isBadRequest());
        register("bob@example.com", "a".repeat(73)).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsPasswordLongerThan72Bytes() throws Exception {
        register("carol@example.com", "é".repeat(40)).andExpect(status().isBadRequest());
    }

    private ResultActions register(String email, String password) throws Exception {
        String body = """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
        return mvc.perform(post("/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
