package com.beepbite.product.exception;

public class ProductProviderException extends RuntimeException {
    public ProductProviderException(String message) {
        super(message);
    }

    public ProductProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}