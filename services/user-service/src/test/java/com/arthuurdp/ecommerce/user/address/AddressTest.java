package com.arthuurdp.ecommerce.user.address;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.http.HttpHeaders.LOCATION;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.arthuurdp.ecommerce.user.profile.ProfileService;
import com.arthuurdp.ecommerce.user.support.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;

class AddressTest extends AbstractIntegrationTest {
    private static final Map<String, String> HOME = Map.of(
            "recipient", "Alice Smith",
            "line1", "Rua das Flores, 100",
            "line2", "Apto 42",
            "city", "Curitiba",
            "region", "PR",
            "postalCode", "80000-000",
            "country", "BR");

    private static final Map<String, String> WORK = Map.of(
            "recipient", "Alice at Work",
            "line1", "500 Market Street",
            "city", "San Francisco",
            "region", "CA",
            "postalCode", "94105",
            "country", "US");

    @Autowired
    MockMvc mvc;

    @Autowired
    ProfileService profileService;

    AddressApi addressApi;

    UUID alice;

    UUID bob;

    @BeforeEach
    void setUp() {
        addressApi = new AddressApi(mvc);
        alice = UUID.randomUUID();
        bob = UUID.randomUUID();
        profileService.createIfMissing(alice);
        profileService.createIfMissing(bob);
    }

    @Test
    void addsAddress() throws Exception {
        ResultActions created = addressApi.create(alice, with(HOME, "recipient", " Alice Smith ")).andExpect(status().isCreated());
        String id = JsonPath.read(created.andReturn().getResponse().getContentAsString(), "$.id");

        created.andExpect(header().string(LOCATION, endsWith("/v1/users/me/addresses/" + id)));
        expectAddress(created, HOME);
        expectAddress(addressApi.getById(alice, id).andExpect(status().isOk()), HOME)
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.updatedAt").isString());
    }

    @Test
    void listsOwnAddressesOldestFirst() throws Exception {
        addressApi.getAll(alice).andExpect(status().isOk()).andExpect(jsonPath("$").isArray()).andExpect(jsonPath("$").isEmpty());

        String home = addressApi.createAndGetId(alice, HOME);
        addressApi.createAndGetId(bob, HOME);
        String work = addressApi.createAndGetId(alice, WORK);

        addressApi.getAll(alice).andExpect(status().isOk()).andExpect(jsonPath("$[*].id", contains(home, work)));
    }

    @Test
    void updatesAddress() throws Exception {
        String id = addressApi.createAndGetId(alice, HOME);

        expectAddress(addressApi.update(alice, id, WORK).andExpect(status().isOk()), WORK).andExpect(jsonPath("$.id").value(id));

        expectAddress(addressApi.getById(alice, id).andExpect(status().isOk()), WORK);
    }

    @Test
    void deletesAddress() throws Exception {
        String id = addressApi.createAndGetId(alice, HOME);

        addressApi.delete(alice, id).andExpect(status().isNoContent());

        expectAddressNotFound(addressApi.getById(alice, id));
        expectAddressNotFound(addressApi.delete(alice, id));
    }

    @Test
    void cannotReachAnotherCustomersAddress() throws Exception {
        String id = addressApi.createAndGetId(alice, HOME);

        expectAddressNotFound(addressApi.getById(bob, id));
        expectAddressNotFound(addressApi.update(bob, id, WORK));
        expectAddressNotFound(addressApi.delete(bob, id));

        expectAddress(addressApi.getById(alice, id).andExpect(status().isOk()), HOME);
    }

    @Test
    void creatingWithoutProfileIs404() throws Exception {
        addressApi.create(UUID.randomUUID(), HOME).andExpect(status().isNotFound()).andExpect(jsonPath("$.title").value("Profile not found"));
    }

    @Test
    void optionalFieldsCanBeMissing() throws Exception {
        Map<String, String> address = without(without(HOME, "line2"), "region");

        expectAddress(addressApi.create(alice, address).andExpect(status().isCreated()), address);
    }

    @Test
    void rejectsInvalidAddress() throws Exception {
        for (String field : List.of("recipient", "line1", "city", "postalCode", "country")) {
            expectRejected(without(HOME, field));
            expectRejected(with(HOME, field, "   "));
        }

        Map<String, Integer> maxLengths = Map.of("recipient", 120, "line1", 200, "line2", 200, "city", 100, "region", 100, "postalCode", 20);
        for (Map.Entry<String, Integer> limit : maxLengths.entrySet()) {
            expectRejected(with(HOME, limit.getKey(), "a".repeat(limit.getValue() + 1)));
            expectRejected(with(HOME, limit.getKey(), "a\u0000b"));
        }

        for (String country : List.of("br", "BRA", "B1")) {
            expectRejected(with(HOME, "country", country));
        }

        addressApi.getAll(alice).andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    private void expectRejected(Map<String, String> address) throws Exception {
        addressApi.create(alice, address).andExpect(status().isBadRequest());
    }

    private static void expectAddressNotFound(ResultActions result) throws Exception {
        result.andExpect(status().isNotFound()).andExpect(jsonPath("$.title").value("Address not found"));
    }

    private static ResultActions expectAddress(ResultActions result, Map<String, String> address) throws Exception {
        for (String field : List.of("recipient", "line1", "line2", "city", "region", "postalCode", "country")) {
            String expected = address.get(field);
            result.andExpect(expected == null ? jsonPath("$." + field).value(nullValue()) : jsonPath("$." + field).value(expected));
        }
        return result;
    }

    private static Map<String, String> with(Map<String, String> address, String field, String value) {
        Map<String, String> copy = new HashMap<>(address);
        copy.put(field, value);
        return copy;
    }

    private static Map<String, String> without(Map<String, String> address, String field) {
        Map<String, String> copy = new HashMap<>(address);
        copy.remove(field);
        return copy;
    }
}
