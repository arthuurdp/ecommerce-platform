package com.arthuurdp.ecommerce.catalog.product;

import java.net.URI;
import java.util.List;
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

import com.arthuurdp.ecommerce.catalog.product.dto.CreateProductRequest;
import com.arthuurdp.ecommerce.catalog.product.dto.ProductResponse;
import com.arthuurdp.ecommerce.catalog.product.dto.UpdateProductRequest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/v1/products")
public class ProductController {
    private final ProductService productService;
    private final ProductMapper productMapper;

    public ProductController(ProductService productService, ProductMapper productMapper) {
        this.productService = productService;
        this.productMapper = productMapper;
    }

    @GetMapping(params = "!ids")
    public ResponseEntity<PagedModel<ProductResponse>> getAllActiveProducts(@RequestParam(required = false) UUID categoryId, @RequestParam(defaultValue = "0") @Min(0) @Max(1000) int page, @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by("name", "id"));
        return ResponseEntity.ok(new PagedModel<>(productService.getAllActive(categoryId, pageRequest).map(productMapper::toResponse)));
    }

    @GetMapping(params = "ids")
    public ResponseEntity<List<ProductResponse>> getAllActiveProductsByIds(@RequestParam @Size(max = 100) List<UUID> ids) {
        return ResponseEntity.ok(productService.getAllActiveByIds(ids).stream().map(productMapper::toResponse).toList());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProductResponse> getActiveProductById(@PathVariable UUID id) {
        return ResponseEntity.ok(productMapper.toResponse(productService.getActiveById(id)));
    }

    @PostMapping
    public ResponseEntity<ProductResponse> createProduct(@Valid @RequestBody CreateProductRequest request) {
        Product product = productService.create(request);
        return ResponseEntity.created(URI.create("/v1/products/" + product.getId())).body(productMapper.toResponse(product));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ProductResponse> updateProduct(@PathVariable UUID id, @Valid @RequestBody UpdateProductRequest request) {
        return ResponseEntity.ok(productMapper.toResponse(productService.update(id, request)));
    }

    @PatchMapping("/{id}/activate")
    public ResponseEntity<ProductResponse> activateProduct(@PathVariable UUID id) {
        return ResponseEntity.ok(productMapper.toResponse(productService.activate(id)));
    }

    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<ProductResponse> deactivateProduct(@PathVariable UUID id) {
        return ResponseEntity.ok(productMapper.toResponse(productService.deactivate(id)));
    }
}