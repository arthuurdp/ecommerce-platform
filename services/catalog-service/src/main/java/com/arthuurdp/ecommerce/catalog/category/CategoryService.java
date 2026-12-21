package com.arthuurdp.ecommerce.catalog.category;

import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.arthuurdp.ecommerce.catalog.category.dto.CreateAndUpdateCategoryRequest;
import com.arthuurdp.ecommerce.catalog.shared.exceptions.NameAlreadyExistsException;
import com.arthuurdp.ecommerce.catalog.shared.exceptions.ResourceNotFoundException;

@Service
public class CategoryService {
    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    public Page<Category> getAllActive(PageRequest pageRequest) {
        return categoryRepository.findByActiveTrue(pageRequest);
    }

    public Category getActiveById(UUID id) {
        return categoryRepository.findByIdAndActiveTrue(id).orElseThrow(() -> new ResourceNotFoundException("Category", "id", id)); 
    }

    public Category create(CreateAndUpdateCategoryRequest request) {
        try {
            Category category = new Category(request.name());
            return categoryRepository.saveAndFlush(category);
        } catch (DataIntegrityViolationException e) {
            throw new NameAlreadyExistsException("Category", request.name());
        }
    }

    public Category update(UUID id, CreateAndUpdateCategoryRequest request) {
        try {
            Category category = findCategoryById(id);
            category.setName(request.name());
            return categoryRepository.saveAndFlush(category);
        } catch (DataIntegrityViolationException e) {
            throw new NameAlreadyExistsException("Category", request.name());
        }
    }

    public Category activate(UUID id) {
        Category category = findCategoryById(id);
        category.setActive(true);
        return categoryRepository.save(category);
    }

    public Category deactivate(UUID id) {
        Category category = findCategoryById(id);
        category.setActive(false);
        return categoryRepository.save(category);
    }

    private Category findCategoryById(UUID id) {
        return categoryRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Category", "id", id));
    }
}
