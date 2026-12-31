package com.arthuurdp.ecommerce.order.support;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

public class ServicesStub {
    private static final String CART_PATH = "/v1/cart";
    private static final String PRODUCTS_PATH = "/v1/products";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final HttpServer server;
    private final Map<UUID, Integer> cart = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Object>> products = new ConcurrentHashMap<>();
    private final AtomicInteger requestCount = new AtomicInteger();
    private volatile Integer cartFailure;
    private volatile Integer catalogFailure;
    private volatile String cartAuthorization;
    private volatile String catalogAuthorization;
    private volatile Duration delay = Duration.ZERO;

    public ServicesStub() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", this::answer);
        server.start();
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void putInCart(UUID productId, int quantity) {
        cart.put(productId, quantity);
    }

    public void emptyCart() {
        cart.clear();
    }

    public void addProduct(UUID id, String name, long priceCents) {
        products.put(id, Map.of("id", id, "name", name, "description", "Created by a test", "priceCents", priceCents, "categoryName", "Books", "active", true));
    }

    public void removeProduct(UUID id) {
        products.remove(id);
    }

    public void failCartWith(int status) {
        cartFailure = status;
    }

    public void failCatalogWith(int status) {
        catalogFailure = status;
    }

    public void delayBy(Duration delay) {
        this.delay = delay;
    }

    public String cartAuthorization() {
        return cartAuthorization;
    }

    public String catalogAuthorization() {
        return catalogAuthorization;
    }

    public int requestCount() {
        return requestCount.get();
    }

    public void reset() {
        cart.clear();
        products.clear();
        requestCount.set(0);
        cartFailure = null;
        catalogFailure = null;
        cartAuthorization = null;
        catalogAuthorization = null;
        delay = Duration.ZERO;
    }

    private void answer(HttpExchange exchange) throws IOException {
        try (exchange) {
            requestCount.incrementAndGet();
            String authorization = exchange.getRequestHeaders().getFirst("Authorization");
            Thread.sleep(delay);
            switch (exchange.getRequestURI().getPath()) {
                case CART_PATH -> answerCart(exchange, authorization);
                case PRODUCTS_PATH -> answerProducts(exchange, authorization);
                default -> exchange.sendResponseHeaders(404, -1);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void answerCart(HttpExchange exchange, String authorization) throws IOException {
        cartAuthorization = authorization;
        if (cartFailure != null) {
            exchange.sendResponseHeaders(cartFailure, -1);
        } else if (authorization == null) {
            exchange.sendResponseHeaders(401, -1);
        } else {
            sendJson(exchange, Map.of("items", cart.entrySet().stream().map(item -> Map.of("productId", item.getKey(), "quantity", item.getValue())).toList()));
        }
    }

    private void answerProducts(HttpExchange exchange, String authorization) throws IOException {
        catalogAuthorization = authorization;
        List<UUID> ids = requestedIds(exchange.getRequestURI().getRawQuery());
        if (catalogFailure != null) {
            exchange.sendResponseHeaders(catalogFailure, -1);
        } else if (ids.isEmpty()) {
            exchange.sendResponseHeaders(400, -1);
        } else {
            sendJson(exchange, ids.stream().map(products::get).filter(Objects::nonNull).toList());
        }
    }

    private static List<UUID> requestedIds(String query) {
        if (query == null) {
            return List.of();
        }
        return Arrays.stream(query.split("&"))
                .filter(parameter -> parameter.startsWith("ids="))
                .map(parameter -> URLDecoder.decode(parameter.substring("ids=".length()), StandardCharsets.UTF_8))
                .flatMap(value -> Arrays.stream(value.split(",")))
                .filter(id -> !id.isBlank())
                .map(UUID::fromString)
                .toList();
    }

    private static void sendJson(HttpExchange exchange, Object body) throws IOException {
        byte[] json = JSON.writeValueAsBytes(body);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, json.length);
        exchange.getResponseBody().write(json);
    }
}
