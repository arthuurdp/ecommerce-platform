package com.arthuurdp.ecommerce.cart.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.arthuurdp.ecommerce.cart.support.AbstractIntegrationTest;

class CartTest extends AbstractIntegrationTest {
    @Autowired
    MockMvc mvc;

    CartApi cartApi;

    UUID alice;

    UUID bob;

    UUID book;

    UUID mug;

    @BeforeEach
    void setUp() {
        cartApi = new CartApi(mvc);
        alice = UUID.randomUUID();
        bob = UUID.randomUUID();
        book = newProduct();
        mug = newProduct();
    }

    @Test
    void newCustomerHasEmptyCart() throws Exception {
        expectEmptyCart(alice);
    }

    @Test
    void addsProduct() throws Exception {
        expectItem(cartApi.add(alice, book, 2), 0, book, 2).andExpect(jsonPath("$.items", hasSize(1)));
        expectItem(cartApi.add(alice, mug, 1), 1, mug, 1).andExpect(jsonPath("$.items", hasSize(2)));

        ResultActions cart = cartApi.get(alice).andExpect(jsonPath("$.items", hasSize(2)));
        expectItem(cart, 0, book, 2);
        expectItem(cart, 1, mug, 1);
    }

    @Test
    void addingAgainIncreasesQuantity() throws Exception {
        cartApi.add(alice, book, 2).andExpect(status().isOk());

        expectItem(cartApi.add(alice, book, 3), 0, book, 5).andExpect(jsonPath("$.items", hasSize(1)));

        expectOnlyItem(alice, book, 5);
    }

    @Test
    void rejectsUnknownProduct() throws Exception {
        cartApi.add(alice, UUID.randomUUID(), 1).andExpect(status().isBadRequest()).andExpect(jsonPath("$.title").value("Unknown product"));

        expectEmptyCart(alice);
    }

    @Test
    void catalogFailureOnlyBlocksAdding() throws Exception {
        cartApi.add(alice, book, 2).andExpect(status().isOk());
        CATALOG.failWith(500);

        cartApi.add(alice, book, 1).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.title").value("Catalog unavailable"));

        expectOnlyItem(alice, book, 2);
        expectItem(cartApi.update(alice, book, 4), 0, book, 4);
        cartApi.remove(alice, book).andExpect(status().isNoContent());
        expectEmptyCart(alice);
    }

    @Test
    void rejectsInvalidQuantity() throws Exception {
        cartApi.add(alice, book, 2).andExpect(status().isOk());
        int requestsBefore = CATALOG.requestCount();

        for (String quantity : List.of("0", "-1", "100", "1.5", "null")) {
            cartApi.addFromJson(alice, """
                    {"productId": "%s", "quantity": %s}
                    """.formatted(book, quantity)).andExpect(status().isBadRequest());
            cartApi.updateFromJson(alice, book, """
                    {"quantity": %s}
                    """.formatted(quantity)).andExpect(status().isBadRequest());
        }
        cartApi.addFromJson(alice, """
                {"productId": "%s"}
                """.formatted(book)).andExpect(status().isBadRequest());
        cartApi.addFromJson(alice, """
                {"quantity": 1}
                """).andExpect(status().isBadRequest());
        cartApi.updateFromJson(alice, book, "{}").andExpect(status().isBadRequest());

        assertThat(CATALOG.requestCount()).isEqualTo(requestsBefore);
        expectOnlyItem(alice, book, 2);
    }

    @Test
    void quantityLimitKeepsOldQuantity() throws Exception {
        cartApi.add(alice, book, 60).andExpect(status().isOk());

        cartApi.add(alice, book, 40).andExpect(status().isConflict()).andExpect(jsonPath("$.title").value("Quantity limit reached"));
        expectOnlyItem(alice, book, 60);

        expectItem(cartApi.add(alice, book, 39), 0, book, 99);
    }

    @Test
    void cartHoldsFiftyProducts() throws Exception {
        cartApi.add(alice, book, 1).andExpect(status().isOk());
        for (int i = 0; i < 49; i++) {
            cartApi.add(alice, newProduct(), 1).andExpect(status().isOk());
        }

        cartApi.add(alice, mug, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.title").value("Cart is full"));

        expectItem(cartApi.add(alice, book, 1), 0, book, 2).andExpect(jsonPath("$.items", hasSize(50)));
    }

    @Test
    void updatesQuantity() throws Exception {
        cartApi.add(alice, book, 5).andExpect(status().isOk());

        expectItem(cartApi.update(alice, book, 2), 0, book, 2);
        expectOnlyItem(alice, book, 2);

        expectItemNotFound(cartApi.update(alice, mug, 2));
        expectOnlyItem(alice, book, 2);
    }

    @Test
    void removesProduct() throws Exception {
        cartApi.add(alice, book, 1).andExpect(status().isOk());
        cartApi.add(alice, mug, 1).andExpect(status().isOk());

        cartApi.remove(alice, book).andExpect(status().isNoContent());

        expectOnlyItem(alice, mug, 1);
        expectItemNotFound(cartApi.remove(alice, book));
    }

    @Test
    void clearsCart() throws Exception {
        cartApi.add(alice, book, 1).andExpect(status().isOk());
        cartApi.add(alice, mug, 1).andExpect(status().isOk());

        cartApi.clear(alice).andExpect(status().isNoContent());
        expectEmptyCart(alice);

        cartApi.clear(alice).andExpect(status().isNoContent());
    }

    @Test
    void cartsAreSeparate() throws Exception {
        cartApi.add(alice, book, 2).andExpect(status().isOk());

        expectItemNotFound(cartApi.update(bob, book, 9));
        expectItemNotFound(cartApi.remove(bob, book));

        cartApi.add(bob, book, 5).andExpect(status().isOk());
        expectOnlyItem(bob, book, 5);
        cartApi.update(bob, book, 7).andExpect(status().isOk());
        expectOnlyItem(alice, book, 2);
        cartApi.remove(bob, book).andExpect(status().isNoContent());
        expectOnlyItem(alice, book, 2);
        cartApi.add(bob, book, 1).andExpect(status().isOk());
        cartApi.clear(bob).andExpect(status().isNoContent());

        expectEmptyCart(bob);
        expectOnlyItem(alice, book, 2);
    }

    @Test
    void simultaneousAddsAllCount() throws Exception {
        List<Future<Integer>> statuses = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(10)) {
            for (int i = 0; i < 10; i++) {
                statuses.add(executor.submit(() -> cartApi.add(alice, book, 1).andReturn().getResponse().getStatus()));
            }
        }

        for (Future<Integer> status : statuses) {
            assertThat(status.get(10, TimeUnit.SECONDS)).isEqualTo(200);
        }
        expectOnlyItem(alice, book, 10);
    }

    private static UUID newProduct() {
        UUID productId = UUID.randomUUID();
        CATALOG.addProduct(productId);
        return productId;
    }

    private void expectEmptyCart(UUID userId) throws Exception {
        cartApi.get(userId).andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray()).andExpect(jsonPath("$.items").isEmpty());
    }

    private void expectOnlyItem(UUID userId, UUID productId, int quantity) throws Exception {
        expectItem(cartApi.get(userId), 0, productId, quantity).andExpect(jsonPath("$.items", hasSize(1)));
    }

    private static ResultActions expectItem(ResultActions result, int index, UUID productId, int quantity) throws Exception {
        return result.andExpect(status().isOk())
                .andExpect(jsonPath("$.items[%d].productId", index).value(productId.toString()))
                .andExpect(jsonPath("$.items[%d].quantity", index).value(quantity));
    }

    private static void expectItemNotFound(ResultActions result) throws Exception {
        result.andExpect(status().isNotFound()).andExpect(jsonPath("$.title").value("Cart item not found"));
    }
}
