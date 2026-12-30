package com.arthuurdp.ecommerce.cart.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.arthuurdp.ecommerce.cart.shared.exceptions.CatalogUnavailableException;
import com.arthuurdp.ecommerce.cart.shared.exceptions.ResourceNotFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(ResourceNotFoundException.class)
    ProblemDetail resourceNotFound(ResourceNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, e.getResource() + " not found", e.getMessage());
    }

    @ExceptionHandler(CatalogUnavailableException.class)
    ProblemDetail catalogUnavailableException(CatalogUnavailableException e) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Catalog unavailable", "The product could not be checked. Try again later.");
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
