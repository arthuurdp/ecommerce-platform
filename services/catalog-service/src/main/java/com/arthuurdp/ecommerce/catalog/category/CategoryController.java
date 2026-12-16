package com.arthuurdp.ecommerce.catalog.category;

import java.net.URI;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.arthuurdp.ecommerce.catalog.category.dto.CategoryResponse;
import com.arthuurdp.ecommerce.catalog.category.dto.CreateAndUpdateCategoryRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/v1/categories")
public class CategoryController {
    private final CategoryService categoryService;
    private final CategoryMapper categoryMapper;

    public CategoryController(CategoryService categoryService, CategoryMapper categoryMapper) {
        this.categoryService = categoryService;
        this.categoryMapper = categoryMapper;
    }

    @GetMapping
    public ResponseEntity<PagedModel<CategoryResponse>> getAllActiveCategories(@RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page, @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by("name", "id"));
        return ResponseEntity.ok(new PagedModel<>(categoryService.getAllActiveCategories(pageRequest).map(categoryMapper::toResponse)));
    }

    @GetMapping("/{id}")
    public ResponseEntity<CategoryResponse> getActiveCategoryById(@PathVariable UUID id) {
        return ResponseEntity.ok(categoryMapper.toResponse(categoryService.getActiveCategoryById(id)));
    }

    @PostMapping
    public ResponseEntity<CategoryResponse> createCategory(@Valid @RequestBody CreateAndUpdateCategoryRequest request) {
        Category category = categoryService.createCategory(request);
        return ResponseEntity.created(URI.create("/v1/categories/" + category.getId())).body(categoryMapper.toResponse(category));
    }

    @PutMapping("/{id}")
    public ResponseEntity<CategoryResponse> updateCategory(@PathVariable UUID id, @Valid @RequestBody CreateAndUpdateCategoryRequest request) {
        return ResponseEntity.ok(categoryMapper.toResponse(categoryService.updateCategory(id, request)));
    }

    @PatchMapping("/{id}/activate")
    public ResponseEntity<CategoryResponse> activateCategory(@PathVariable UUID id) {
        return ResponseEntity.ok(categoryMapper.toResponse(categoryService.activateCategory(id)));
    }

    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<CategoryResponse> deactivateCategory(@PathVariable UUID id) {
        return ResponseEntity.ok(categoryMapper.toResponse(categoryService.deactivateCategory(id)));
    }
}
