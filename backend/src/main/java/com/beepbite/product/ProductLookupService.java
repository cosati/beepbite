package com.beepbite.product;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ProductLookupService {
    private static final Logger logger = LoggerFactory.getLogger(ProductLookupService.class);

    private final ProductRepository productRepository;
    private final List<ProductProvider> providers;
    private final CircuitBreakerRegistry circuitBreakerRegistry;

    public ProductLookupService(
            ProductRepository productRepository,
            List<ProductProvider> availableProviders,
            ProductProviderProperties properties,
            CircuitBreakerRegistry circuitBreakerRegistry) {
        this.productRepository = productRepository;
        this.providers = orderProviders(availableProviders, properties.getProviderOrder());
        this.circuitBreakerRegistry = circuitBreakerRegistry;
    }

    public ProductLookupResult lookup(Barcode barcode) {
        Optional<Product> localProduct = productRepository.findByBarcode(barcode);
        if (localProduct.isPresent()) {
            return new ProductLookupResult.Found(localProduct.get(), false);
        }

        boolean providerReturnedNotFound = false;
        boolean providerFailed = false;
        for (ProductProvider provider : providers) {
            CircuitBreaker circuitBreaker = circuitBreakerRegistry.circuitBreaker(provider.name());
            Optional<Product> result;
            try {
                result = circuitBreaker.executeSupplier(() -> provider.findByBarcode(barcode));
            } catch (RuntimeException exception) {
                providerFailed = true;
                logger.warn("Product provider {} failed for barcode {}", provider.name(), barcode.value(), exception);
                continue;
            }

            if (result.isEmpty()) {
                providerReturnedNotFound = true;
                continue;
            }

            Product fetchedProduct = result.get();
            if (fetchedProduct.getBarcode() != null && !fetchedProduct.getBarcode().equals(barcode)) {
                providerFailed = true;
                logger.warn("Product provider {} returned a different barcode for {}", provider.name(), barcode.value());
                continue;
            }

            fetchedProduct.setBarcode(barcode);
            return new ProductLookupResult.Found(productRepository.save(fetchedProduct), true);
        }

        if (providerReturnedNotFound || !providerFailed) {
            return new ProductLookupResult.NotFound();
        }
        return new ProductLookupResult.Error();
    }

    private static List<ProductProvider> orderProviders(
            List<ProductProvider> availableProviders, List<String> providerOrder) {
        Map<String, ProductProvider> providersByName = new HashMap<>();
        for (ProductProvider provider : availableProviders) {
            if (providersByName.put(provider.name(), provider) != null) {
                throw new IllegalStateException("Duplicate product provider name: " + provider.name());
            }
        }

        List<ProductProvider> orderedProviders = new ArrayList<>();
        for (String providerName : providerOrder) {
            ProductProvider provider = providersByName.remove(providerName);
            if (provider == null) {
                throw new IllegalStateException("Configured product provider is not available: " + providerName);
            }
            orderedProviders.add(provider);
        }
        return List.copyOf(orderedProviders);
    }
}