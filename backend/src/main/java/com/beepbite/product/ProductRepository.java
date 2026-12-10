package com.beepbite.product;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, Long> {
    Optional<Product> findByBarcode(Barcode barcode);

    Optional<Product> findByBuiltinKey(String builtinKey);

    /**
     * Products whose name, brand or barcode matches a LIKE pattern, ignoring case, newest first.
     * The pattern is escaped with backslashes, PostgreSQL's default LIKE escape character.
     */
    @Query(nativeQuery = true, value = """
            SELECT * FROM product
            WHERE name ILIKE :pattern OR brand ILIKE :pattern OR barcode LIKE :pattern
            ORDER BY created_at DESC, id DESC
            LIMIT :limit OFFSET :offset
            """)
    List<Product> search(@Param("pattern") String pattern, @Param("limit") int limit, @Param("offset") long offset);
}
