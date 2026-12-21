package com.arthuurdp.ecommerce.catalog.product;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProductRepository extends JpaRepository<Product, UUID> {
    @EntityGraph(attributePaths = "category")
    Optional<Product> findByIdAndActiveTrue(UUID id);
    @EntityGraph(attributePaths = "category")
    Page<Product> findByActiveTrue(Pageable pageable);
    @EntityGraph(attributePaths = "category")
    List<Product> findByIdInAndActiveTrue(Collection<UUID> ids);
    @EntityGraph(attributePaths = "category")
    Page<Product> findByCategoryIdAndActiveTrue(UUID categoryId, Pageable pageable);
    @Override
    @EntityGraph(attributePaths = "category")
    Optional<Product> findById(UUID id);
}
