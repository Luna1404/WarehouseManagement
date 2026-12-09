
package com.warehouse.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import com.warehouse.model.Product;

@Repository
public interface ProductRepository
        extends MongoRepository<Product, String> {

    Optional<Product> findByProductCode(String productCode);

    List<Product> findByNameContainingIgnoreCase(String name);

    List<Product> findByCategoryIgnoreCase(String category);

    List<Product> findByQuantityLessThanEqual(int quantity);

    boolean existsByProductCode(String productCode);
}
