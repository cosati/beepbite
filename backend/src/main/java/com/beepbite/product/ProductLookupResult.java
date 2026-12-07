package com.beepbite.product;

public sealed interface ProductLookupResult {
    record Found(Product product, boolean newlyFetched) implements ProductLookupResult {
    }

    record NotFound() implements ProductLookupResult {
    }

    record Error() implements ProductLookupResult {
    }
}