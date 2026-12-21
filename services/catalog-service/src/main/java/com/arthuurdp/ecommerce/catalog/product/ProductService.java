package com.arthuurdp.ecommerce.catalog.product;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.arthuurdp.ecommerce.catalog.category.Category;
import com.arthuurdp.ecommerce.catalog.category.CategoryRepository;
import com.arthuurdp.ecommerce.catalog.product.dto.CreateProductRequest;
import com.arthuurdp.ecommerce.catalog.product.dto.UpdateProductRequest;
import com.arthuurdp.ecommerce.catalog.shared.exceptions.ResourceNotFoundException;
import com.arthuurdp.ecommerce.catalog.shared.exceptions.UnknownCategoryException;

@Service
public class ProductService {
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
    }

    public Page<Product> getAllActive(PageRequest pageRequest) {
        return productRepository.findByActiveTrue(pageRequest);
    }

    public Product getActiveById(UUID id) {
        return productRepository.findByIdAndActiveTrue(id).orElseThrow(() -> new ResourceNotFoundException("Product", "id", id));
    }

    public Product create(CreateProductRequest request) {
        Category category = categoryRepository.findByIdAndActiveTrue(request.categoryId()).orElseThrow(() -> new UnknownCategoryException(request.categoryId()));
        Product product = new Product(category, request.name(), request.description(), request.priceCents());
        return productRepository.save(product);
    }

    @Transactional
    public Product update(UUID id, UpdateProductRequest request) {
        Product product = findProductById(id);
        if (!product.getCategory().getId().equals(request.categoryId())) {
            Category category = categoryRepository.findByIdAndActiveTrue(request.categoryId()).orElseThrow(() -> new UnknownCategoryException(request.categoryId()));
            product.setCategory(category);
        }
        product.setName(request.name());
        product.setDescription(request.description());
        product.setPriceCents(request.priceCents());
        return productRepository.save(product);
    }
    
    @Transactional
    public Product activate(UUID id) {
        Product product = findProductById(id);
        product.setActive(true);
        return productRepository.save(product);
    }

    @Transactional
    public Product deactivate(UUID id) {
        Product product = findProductById(id);
        product.setActive(false);
        return productRepository.save(product);
    }

    private Product findProductById(UUID id) {
        return productRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Product", "id", id));
    }
}
