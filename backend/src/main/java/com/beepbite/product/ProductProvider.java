package com.beepbite.product;

import java.util.Optional;

public interface ProductProvider {
    String name();

    Optional<Product> findByBarcode(Barcode barcode);
}