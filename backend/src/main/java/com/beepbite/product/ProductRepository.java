package com.beepbite.product;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {
    Optional<Product> findByBarcode(Barcode barcode);

    Optional<Product> findByBuiltinKey(String builtinKey);
}