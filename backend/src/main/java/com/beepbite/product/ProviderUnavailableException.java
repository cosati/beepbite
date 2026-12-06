package com.beepbite.product;

public class ProviderUnavailableException extends ProductProviderException {
    public ProviderUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}