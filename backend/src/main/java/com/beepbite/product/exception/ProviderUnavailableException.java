package com.beepbite.product.exception;

public class ProviderUnavailableException extends ProductProviderException {
    public ProviderUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}