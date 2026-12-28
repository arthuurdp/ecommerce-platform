package com.arthuurdp.ecommerce.user.profile;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.arthuurdp.ecommerce.user.support.AbstractIntegrationTest;

class ProfileTest extends AbstractIntegrationTest {
    @Autowired
    MockMvc mvc;

    @Autowired
    ProfileService profileService;

    ProfileApi profileApi;

    UUID alice;

    @BeforeEach
    void setUp() {
        profileApi = new ProfileApi(mvc);
        alice = UUID.randomUUID();
        profileService.createIfMissing(alice);
    }

    @Test
    void readsOwnProfile() throws Exception {
        profileApi.get(alice)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(alice.toString()))
                .andExpect(jsonPath("$.fullName").value(nullValue()))
                .andExpect(jsonPath("$.phone").value(nullValue()))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.updatedAt").isString());
    }

    @Test
    void missingProfileIs404() throws Exception {
        UUID stranger = UUID.randomUUID();

        profileApi.get(stranger).andExpect(status().isNotFound()).andExpect(jsonPath("$.title").value("Profile not found"));
        profileApi.update(stranger, profileJson("Bob Jones", "+5511987654321")).andExpect(status().isNotFound()).andExpect(jsonPath("$.title").value("Profile not found"));
    }

    @Test
    void updatesProfile() throws Exception {
        profileApi.update(alice, profileJson(" Alice Smith ", "+5511987654321"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(alice.toString()))
                .andExpect(jsonPath("$.fullName").value("Alice Smith"))
                .andExpect(jsonPath("$.phone").value("+5511987654321"));

        expectProfile(alice, "Alice Smith", "+5511987654321");
    }

    @Test
    void phoneIsOptional() throws Exception {
        profileApi.update(alice, profileJson("Alice Smith", "+5511987654321")).andExpect(status().isOk());

        profileApi.update(alice, """
                {"fullName": "Alice Smith"}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.phone").value(nullValue()));

        profileApi.get(alice).andExpect(jsonPath("$.fullName").value("Alice Smith")).andExpect(jsonPath("$.phone").value(nullValue()));
    }

    @Test
    void rejectsInvalidProfile() throws Exception {
        profileApi.update(alice, profileJson("Alice Smith", "+5511987654321")).andExpect(status().isOk());

        profileApi.update(alice, """
                {"phone": "+5511987654321"}
                """).andExpect(status().isBadRequest());
        profileApi.update(alice, profileJson("   ", "+5511987654321")).andExpect(status().isBadRequest());
        profileApi.update(alice, profileJson("a".repeat(121), "+5511987654321")).andExpect(status().isBadRequest());
        profileApi.update(alice, profileJson("Alice\\u0000Smith", "+5511987654321")).andExpect(status().isBadRequest());
        profileApi.update(alice, profileJson("Alice Smith", "abc")).andExpect(status().isBadRequest());
        profileApi.update(alice, profileJson("Alice Smith", "11987654321")).andExpect(status().isBadRequest());
        profileApi.update(alice, profileJson("Alice Smith", "+0123456789")).andExpect(status().isBadRequest());
        profileApi.update(alice, profileJson("Alice Smith", "+1234567890123456")).andExpect(status().isBadRequest());

        expectProfile(alice, "Alice Smith", "+5511987654321");
    }

    @Test
    void updateChangesOnlyOwnProfile() throws Exception {
        UUID bob = UUID.randomUUID();
        profileService.createIfMissing(bob);
        profileApi.update(alice, profileJson("Alice Smith", "+5511987654321")).andExpect(status().isOk());

        profileApi.update(bob, profileJson("Bob Jones", "+14155550123")).andExpect(status().isOk());

        expectProfile(alice, "Alice Smith", "+5511987654321");
        expectProfile(bob, "Bob Jones", "+14155550123");
    }

    private void expectProfile(UUID userId, String fullName, String phone) throws Exception {
        profileApi.get(userId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.fullName").value(fullName))
                .andExpect(jsonPath("$.phone").value(phone));
    }

    private static String profileJson(String fullName, String phone) {
        return """
                {"fullName": "%s", "phone": "%s"}
                """.formatted(fullName, phone);
    }
}
