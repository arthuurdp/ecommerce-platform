package com.arthuurdp.ecommerce.catalog.category;

import static org.hamcrest.Matchers.contains;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.arthuurdp.ecommerce.catalog.support.AbstractIntegrationTest;
import com.arthuurdp.ecommerce.catalog.support.CatalogApi;
import com.arthuurdp.ecommerce.catalog.support.TestTokens;

class CategoryTest extends AbstractIntegrationTest {
    @Autowired
    MockMvc mvc;

    CatalogApi catalogApi;

    @BeforeEach
    void setUp() {
        catalogApi = new CatalogApi(mvc);
    }

    @Test
    void adminCreatesCategory() throws Exception {
        catalogApi.createCategory("  Books  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.name").value("Books"))
                .andExpect(jsonPath("$.active").value(true));

        mvc.perform(get("/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", contains("Books")));
    }

    @Test
    void duplicateNameIsRejectedIgnoringCase() throws Exception {
        catalogApi.createCategory("Books").andExpect(status().isCreated());

        catalogApi.createCategory("BOOKS")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Category name already exists"));
    }

    @Test
    void listIsOrderedAndHidesInactive() throws Exception {
        catalogApi.createCategory("Music").andExpect(status().isCreated());
        catalogApi.createCategory("Books").andExpect(status().isCreated());
        String gamesId = catalogApi.createCategoryAndGetId("Games");
        catalogApi.deactivateCategory(gamesId).andExpect(status().isOk());

        mvc.perform(get("/v1/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", contains("Books", "Music")))
                .andExpect(jsonPath("$.page.totalElements").value(2));
    }

    @Test
    void listsActiveCategoriesInPages() throws Exception {
        catalogApi.createCategory("Music").andExpect(status().isCreated());
        catalogApi.createCategory("Books").andExpect(status().isCreated());
        catalogApi.createCategory("Games").andExpect(status().isCreated());

        mvc.perform(get("/v1/categories").param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", contains("Books", "Games")))
                .andExpect(jsonPath("$.page.size").value(2))
                .andExpect(jsonPath("$.page.number").value(0))
                .andExpect(jsonPath("$.page.totalElements").value(3))
                .andExpect(jsonPath("$.page.totalPages").value(2));

        mvc.perform(get("/v1/categories").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].name", contains("Music")));
    }

    @Test
    void rejectsInvalidPaging() throws Exception {
        mvc.perform(get("/v1/categories").param("size", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/categories").param("size", "101")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/categories").param("page", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/categories").param("page", "1001")).andExpect(status().isBadRequest());
        mvc.perform(get("/v1/categories").param("page", "abc")).andExpect(status().isBadRequest());
    }

    @Test
    void anyoneReadsActiveCategoryById() throws Exception {
        String booksId = catalogApi.createCategoryAndGetId("Books");

        mvc.perform(get("/v1/categories/{id}", booksId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Books"));
    }

    @Test
    void inactiveOrUnknownCategoryByIdIs404() throws Exception {
        String gamesId = catalogApi.createCategoryAndGetId("Games");
        catalogApi.deactivateCategory(gamesId).andExpect(status().isOk());

        mvc.perform(get("/v1/categories/{id}", gamesId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Category not found"));
        mvc.perform(get("/v1/categories/{id}", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Category not found"));
        mvc.perform(get("/v1/categories/abc")).andExpect(status().isBadRequest());
    }

    @Test
    void deactivateAndActivateCategory() throws Exception {
        String gamesId = catalogApi.createCategoryAndGetId("Games");

        catalogApi.deactivateCategory(gamesId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mvc.perform(get("/v1/categories")).andExpect(jsonPath("$.content").isEmpty());

        catalogApi.activateCategory(gamesId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        mvc.perform(get("/v1/categories")).andExpect(jsonPath("$.content[*].name", contains("Games")));
    }

    @Test
    void activatingOrDeactivatingUnknownCategoryIs404() throws Exception {
        String unknownId = UUID.randomUUID().toString();

        catalogApi.activateCategory(unknownId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Category not found"));
        catalogApi.deactivateCategory(unknownId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Category not found"));
    }

    @Test
    void onlyAdminsManageCategories() throws Exception {
        String gamesId = catalogApi.createCategoryAndGetId("Games");

        mvc.perform(patch("/v1/categories/{id}/deactivate", gamesId)).andExpect(status().isUnauthorized());
        mvc.perform(patch("/v1/categories/{id}/deactivate", gamesId).header(AUTHORIZATION, TestTokens.customer())).andExpect(status().isForbidden());
    }

    @Test
    void adminRenamesCategory() throws Exception {
        String musicId = catalogApi.createCategoryAndGetId("Music");

        catalogApi.renameCategory(musicId, "Music & Audio")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Music & Audio"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void renameChangingOnlyTheCaseIsAllowed() throws Exception {
        String booksId = catalogApi.createCategoryAndGetId("Books");

        catalogApi.renameCategory(booksId, "BOOKS")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("BOOKS"));
    }

    @Test
    void renameToExistingNameIsRejected() throws Exception {
        catalogApi.createCategory("Books").andExpect(status().isCreated());
        String musicId = catalogApi.createCategoryAndGetId("Music");

        catalogApi.renameCategory(musicId, "books")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Category name already exists"));
    }

    @Test
    void renameUnknownCategoryIs404() throws Exception {
        catalogApi.renameCategory(UUID.randomUUID().toString(), "Books")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Category not found"));
    }

    @Test
    void rejectsInvalidName() throws Exception {
        catalogApi.createCategory("").andExpect(status().isBadRequest());
        catalogApi.createCategory("   ").andExpect(status().isBadRequest());
        catalogApi.createCategory("a".repeat(81)).andExpect(status().isBadRequest());
        catalogApi.createCategory("a\\u0000b").andExpect(status().isBadRequest());

        String booksId = catalogApi.createCategoryAndGetId("Books");
        catalogApi.renameCategory(booksId, "").andExpect(status().isBadRequest());
        catalogApi.renameCategory(booksId, "a".repeat(81)).andExpect(status().isBadRequest());
    }
}
