package com.arthuurdp.ecommerce.order.shared.exceptions;

public class ServiceUnavailableException extends RuntimeException {
    private final String service;

    public ServiceUnavailableException(String service, Throwable cause) {
        super(service + " unavailable", cause);
        this.service = service;
    }

    public String getService() {
        return service;
    }
}
