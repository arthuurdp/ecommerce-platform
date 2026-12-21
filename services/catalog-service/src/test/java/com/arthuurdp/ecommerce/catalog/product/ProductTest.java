package com.arthuurdp.ecommerce.catalog.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.LOCATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.arthuurdp.ecommerce.catalog.category.CategoryApi;
import com.arthuurdp.ecommerce.catalog.support.AbstractIntegrationTest;
import com.arthuurdp.ecommerce.catalog.support.TestTokens;
import com.jayway.jsonpath.JsonPath;

class ProductTest extends AbstractIntegrationTest {
    @Autowired
    MockMvc mvc;

    CategoryApi categoryApi;
    ProductApi productApi;
    String booksId;

    @BeforeEach
    void setUp() throws Exception {
        categoryApi = new CategoryApi(mvc);
        productApi = new ProductApi(mvc);
        booksId = categoryApi.createAndGetId("Books");
    }

    @Test
    void adminCreatesProductAndAnyoneReadsIt() throws Exception {
        MvcResult result = productApi.create(booksId, "Clean Code", 4990)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isString())
                .andReturn();
        String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        assertThat(result.getResponse().getHeader(LOCATION)).endsWith("/v1/products/" + id);

        mvc.perform(get("/v1/products/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.name").value("Clean Code"))
                .andExpect(jsonPath("$.description").value("A description"))
                .andExpect(jsonPath("$.priceCents").value(4990))
                .andExpect(jsonPath("$.categoryId").value(booksId))
                .andExpect(jsonPath("$.categoryName").value("Books"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.updatedAt").isString());
    }

    @Test
    void onlyAdminsManageProducts() throws Exception {
        String json = productJson(booksId, "Clean Code", "A description", "4990");

        mvc.perform(post("/v1/products").contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isUnauthorized());
        mvc.perform(post("/v1/products").header(AUTHORIZATION, TestTokens.customer()).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isForbidden());

        String id = productApi.createAndGetId(booksId, "Clean Code", 4990);
        mvc.perform(put("/v1/products/{id}", id).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isUnauthorized());
        mvc.perform(put("/v1/products/{id}", id).header(AUTHORIZATION, TestTokens.customer()).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isForbidden());
        mvc.perform(patch("/v1/products/{id}/deactivate", id)).andExpect(status().isUnauthorized());
        mvc.perform(patch("/v1/products/{id}/deactivate", id).header(AUTHORIZATION, TestTokens.customer())).andExpect(status().isForbidden());
        mvc.perform(patch("/v1/products/{id}/activate", id).header(AUTHORIZATION, TestTokens.customer())).andExpect(status().isForbidden());
    }

    @Test
    void rejectsInvalidPrice() throws Exception {
        productApi.createFromJson(productJson(booksId, "Clean Code", "A description", "0")).andExpect(status().isBadRequest());
        productApi.createFromJson(productJson(booksId, "Clean Code", "A description", "-1")).andExpect(status().isBadRequest());
        productApi.createFromJson(productJson(booksId, "Clean Code", "A description", "10.50")).andExpect(status().isBadRequest());
        productApi.createFromJson(productJson(booksId, "Clean Code", "A description", "100000000")).andExpect(status().isBadRequest());
        productApi.createFromJson("""
                {"categoryId": "%s", "name": "Clean Code", "description": "A description"}
                """.formatted(booksId)).andExpect(status().isBadRequest());

        productApi.create(booksId, "Cheapest", 1).andExpect(status().isCreated());
        productApi.create(booksId, "Most expensive", 99_999_999).andExpect(status().isCreated());
    }

    @Test
    void rejectsInvalidText() throws Exception {
        productApi.createFromJson(productJson(booksId, "", "A description", "4990")).andExpect(status().isBadRequest());
        productApi.createFromJson(productJson(booksId, "   ", "A description", "4990")).andExpect(status().isBadRequest());
        productApi.createFromJson(productJson(booksId, "a".repeat(201), "A description", "4990")).andExpect(status().isBadRequest());
        productApi.createFromJson(productJson(booksId, "a\\u0000b", "A description", "4990")).andExpect(status().isBadRequest());
        productApi.createFromJson(productJson(booksId, "Clean Code", "", "4990")).andExpect(status().isBadRequest());
        productApi.createFromJson(productJson(booksId, "Clean Code", "a".repeat(2001), "4990")).andExpect(status().isBadRequest());
        productApi.createFromJson(productJson(booksId, "Clean Code", "a\\u0000b", "4990")).andExpect(status().isBadRequest());

        productApi.createFromJson(productJson(booksId, "a".repeat(200), "a".repeat(2000), "4990")).andExpect(status().isCreated());
        productApi.createFromJson(productJson(booksId, "Clean Code", "Line one\\nLine two", "4990"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Line one\nLine two"));
    }

    @Test
    void unknownOrInactiveCategoryIsRejected() throws Exception {
        productApi.create(UUID.randomUUID().toString(), "Clean Code", 4990)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Unknown category"));

        String gamesId = categoryApi.createAndGetId("Games");
        categoryApi.deactivate(gamesId).andExpect(status().isOk());
        productApi.create(gamesId, "Chess Set", 4990)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Unknown category"));

        productApi.createFromJson("""
                {"name": "Clean Code", "description": "A description", "priceCents": 4990}
                """).andExpect(status().isBadRequest());
        productApi.createFromJson(productJson("abc", "Clean Code", "A description", "4990")).andExpect(status().isBadRequest());
    }

    @Test
    void adminUpdatesProduct() throws Exception {
        String id = productApi.createAndGetId(booksId, "Clean Code", 4990);
        String musicId = categoryApi.createAndGetId("Music");

        productApi.updateFromJson(id, """
                {"categoryId": "%s", "name": "Kind of Blue", "description": "A jazz album", "priceCents": 2990, "active": true}
                """.formatted(musicId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Kind of Blue"));

        mvc.perform(get("/v1/products/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Kind of Blue"))
                .andExpect(jsonPath("$.description").value("A jazz album"))
                .andExpect(jsonPath("$.priceCents").value(2990))
                .andExpect(jsonPath("$.categoryId").value(musicId))
                .andExpect(jsonPath("$.categoryName").value("Music"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void editingKeepsInactiveCategory() throws Exception {
        String id = productApi.createAndGetId(booksId, "Clean Code", 4990);
        categoryApi.deactivate(booksId).andExpect(status().isOk());

        productApi.update(id, booksId, "Clean Code, 2nd edition", 5990)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Clean Code, 2nd edition"))
                .andExpect(jsonPath("$.categoryName").value("Books"));
    }

    @Test
    void movingProductToInactiveCategoryIsRejected() throws Exception {
        String id = productApi.createAndGetId(booksId, "Clean Code", 4990);
        String musicId = categoryApi.createAndGetId("Music");
        categoryApi.deactivate(musicId).andExpect(status().isOk());

        productApi.update(id, musicId, "Clean Code", 4990)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Unknown category"));

        mvc.perform(get("/v1/products/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoryName").value("Books"));
    }

    @Test
    void deactivatedProductIsHidden() throws Exception {
        String id = productApi.createAndGetId(booksId, "Clean Code", 4990);

        productApi.deactivate(id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/v1/products/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Product not found"));

        productApi.activate(id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        mvc.perform(get("/v1/products/{id}", id)).andExpect(status().isOk());
    }

    @Test
    void inactiveProductCanStillBeEdited() throws Exception {
        String id = productApi.createAndGetId(booksId, "Clean Code", 4990);
        productApi.deactivate(id).andExpect(status().isOk());

        productApi.update(id, booksId, "Clean Code, 2nd edition", 5990)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Clean Code, 2nd edition"))
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void activatingOrDeactivatingUnknownProductIs404() throws Exception {
        String unknownId = UUID.randomUUID().toString();

        productApi.activate(unknownId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Product not found"));
        productApi.deactivate(unknownId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Product not found"));
    }

    @Test
    void unknownProductIs404() throws Exception {
        String unknownId = UUID.randomUUID().toString();

        mvc.perform(get("/v1/products/{id}", unknownId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Product not found"));
        productApi.update(unknownId, booksId, "Clean Code", 4990)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Product not found"));
    }

    @Test
    void malformedIdIs400() throws Exception {
        mvc.perform(get("/v1/products/abc")).andExpect(status().isBadRequest());
        productApi.update("abc", booksId, "Clean Code", 4990).andExpect(status().isBadRequest());
        productApi.deactivate("abc").andExpect(status().isBadRequest());
    }

    private static String productJson(String categoryId, String name, String description, String priceCents) {
        return """
                {"categoryId": "%s", "name": "%s", "description": "%s", "priceCents": %s}
                """.formatted(categoryId, name, description, priceCents);
    }
}
