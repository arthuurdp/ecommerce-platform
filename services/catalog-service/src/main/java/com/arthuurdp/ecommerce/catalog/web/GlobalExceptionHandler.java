package com.arthuurdp.ecommerce.catalog.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.arthuurdp.ecommerce.catalog.shared.exceptions.NameAlreadyExistsException;
import com.arthuurdp.ecommerce.catalog.shared.exceptions.ResourceNotFoundException;
import com.arthuurdp.ecommerce.catalog.shared.exceptions.UnknownCategoryException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(NameAlreadyExistsException.class)
    ProblemDetail nameAlreadyExists(NameAlreadyExistsException e) {
        return problem(HttpStatus.CONFLICT, e.getResource() + " name already exists", e.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    ProblemDetail resourceNotFound(ResourceNotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, e.getResource() + " not found", e.getMessage());
    }

    @ExceptionHandler(UnknownCategoryException.class)
    ProblemDetail unknownCategory(UnknownCategoryException e) {
        return problem(HttpStatus.BAD_REQUEST, "Unknown category", e.getMessage());
    }

    private static ProblemDetail problem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
