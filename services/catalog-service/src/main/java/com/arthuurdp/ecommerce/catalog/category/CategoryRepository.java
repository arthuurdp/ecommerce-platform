package com.arthuurdp.ecommerce.catalog.category;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, UUID> {
    Optional<Category> findByIdAndActiveTrue(UUID id);
    Page<Category> findByActiveTrue(Pageable pageable);
}