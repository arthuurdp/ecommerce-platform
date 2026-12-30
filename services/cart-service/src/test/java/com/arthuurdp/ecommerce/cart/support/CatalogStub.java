package com.arthuurdp.ecommerce.cart.support;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

public class CatalogStub {
    private static final String PRODUCTS_PATH = "/v1/products/";

    private final HttpServer server;
    private final Set<String> productIds = ConcurrentHashMap.newKeySet();
    private final AtomicInteger requestCount = new AtomicInteger();
    private volatile Integer failureStatus;
    private volatile Duration delay = Duration.ZERO;

    public CatalogStub() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext(PRODUCTS_PATH, this::answer);
        server.start();
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void addProduct(UUID id) {
        productIds.add(id.toString());
    }

    public void failWith(int status) {
        failureStatus = status;
    }

    public void delayBy(Duration delay) {
        this.delay = delay;
    }

    public int requestCount() {
        return requestCount.get();
    }

    public void reset() {
        productIds.clear();
        requestCount.set(0);
        failureStatus = null;
        delay = Duration.ZERO;
    }

    private void answer(HttpExchange exchange) throws IOException {
        try (exchange) {
            requestCount.incrementAndGet();
            int status = statusFor(exchange.getRequestURI().getPath().substring(PRODUCTS_PATH.length()));
            Thread.sleep(delay);
            exchange.sendResponseHeaders(status, -1);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private int statusFor(String productId) {
        if (failureStatus != null) {
            return failureStatus;
        }
        return productIds.contains(productId) ? 200 : 404;
    }
}
