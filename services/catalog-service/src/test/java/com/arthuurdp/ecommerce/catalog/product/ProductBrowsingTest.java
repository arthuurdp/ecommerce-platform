package com.arthuurdp.ecommerce.catalog.product;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.arthuurdp.ecommerce.catalog.category.CategoryApi;
import com.arthuurdp.ecommerce.catalog.support.AbstractIntegrationTest;

class ProductBrowsingTest extends AbstractIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    private ProductApi productApi;
    private CategoryApi categoryApi;
    private String booksId;

    @BeforeEach
    void setUp() throws Exception {
        productApi = new ProductApi(mockMvc);
        categoryApi = new CategoryApi(mockMvc);
        booksId = categoryApi.createAndGetId("Books");
    }

    @Test
    void listsActiveProductsInPages() throws Exception {
        productApi.create(booksId, "Refactoring", 5990).andExpect(status().isCreated());
        productApi.create(booksId, "Clean Code", 4990).andExpect(status().isCreated());
        productApi.create(booksId, "Domain-Driven Design", 6990).andExpect(status().isCreated());
        String algorithmsId = productApi.createAndGetId(booksId, "Algorithms", 7990);
        productApi.deactivate(algorithmsId).andExpect(status().isOk());

        mockMvc.perform(get("/v1/products").param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", contains("Clean Code", "Domain-Driven Design")))
                .andExpect(jsonPath("$.content[0].categoryName").value("Books"))
                .andExpect(jsonPath("$.page.size").value(2))
                .andExpect(jsonPath("$.page.number").value(0))
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.page.totalPages").value(2));

        mockMvc.perform(get("/v1/products").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", contains("Refactoring")));

        mockMvc.perform(get("/v1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.size").value(20))
                .andExpect(jsonPath("$.page.number").value(0));
    }

    @Test
    void filtersByCategory() throws Exception {
        String musicId = categoryApi.createAndGetId("Music");
        productApi.create(booksId, "Clean Code", 4990).andExpect(status().isCreated());
        productApi.create(musicId, "Kind of Blue", 2990).andExpect(status().isCreated());

        mockMvc.perform(get("/v1/products").param("categoryId", musicId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", contains("Kind of Blue")))
                .andExpect(jsonPath("$.page.totalElements").value(1));

        mockMvc.perform(get("/v1/products").param("categoryId", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.page.totalElements").value(0));

        mockMvc.perform(get("/v1/products").param("categoryId", "abc")).andExpect(status().isBadRequest());
    }

    @Test
    void productsInInactiveCategoryStayListed() throws Exception {
        productApi.create(booksId, "Clean Code", 4990).andExpect(status().isCreated());
        categoryApi.deactivate(booksId).andExpect(status().isOk());

        mockMvc.perform(get("/v1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", contains("Clean Code")));
        mockMvc.perform(get("/v1/products").param("categoryId", booksId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", contains("Clean Code")));
    }

    @Test
    void rejectsInvalidPaging() throws Exception {
        mockMvc.perform(get("/v1/products").param("size", "0")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/v1/products").param("size", "101")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/v1/products").param("page", "-1")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/v1/products").param("page", "1001")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/v1/products").param("page", "abc")).andExpect(status().isBadRequest());
    }

    @Test
    void findsProductsByIds() throws Exception {
        String cleanCodeId = productApi.createAndGetId(booksId, "Clean Code", 4990);
        String refactoringId = productApi.createAndGetId(booksId, "Refactoring", 5990);
        String algorithmsId = productApi.createAndGetId(booksId, "Algorithms", 7990);
        productApi.deactivate(algorithmsId).andExpect(status().isOk());
        String unknownId = UUID.randomUUID().toString();

        mockMvc.perform(get("/v1/products").param("ids", String.join(",", cleanCodeId, refactoringId, algorithmsId, unknownId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].id", containsInAnyOrder(cleanCodeId, refactoringId)))
                .andExpect(jsonPath("$[*].categoryName", contains("Books", "Books")));
    }

    @Test
    void rejectsMoreThan100Ids() throws Exception {
        String hundredIds = Stream.generate(() -> UUID.randomUUID().toString()).limit(100).collect(Collectors.joining(","));
        String hundredAndOneIds = Stream.generate(() -> UUID.randomUUID().toString()).limit(101).collect(Collectors.joining(","));

        mockMvc.perform(get("/v1/products").param("ids", hundredIds))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get("/v1/products").param("ids", hundredAndOneIds)).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsMalformedIds() throws Exception {
        mockMvc.perform(get("/v1/products").param("ids", "abc")).andExpect(status().isBadRequest());
    }

    @Test
    void browsingIgnoresInvalidToken() throws Exception {
        String cleanCodeId = productApi.createAndGetId(booksId, "Clean Code", 4990);

        mockMvc.perform(get("/v1/products").header(AUTHORIZATION, "Bearer garbage")).andExpect(status().isOk());
        mockMvc.perform(get("/v1/products").param("ids", cleanCodeId).header(AUTHORIZATION, "Bearer garbage")).andExpect(status().isOk());
        mockMvc.perform(get("/v1/products/{id}", cleanCodeId).header(AUTHORIZATION, "Bearer garbage")).andExpect(status().isOk());
    }
}
