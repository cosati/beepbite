package com.beepbite.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.beepbite.product.exception.ProviderUnavailableException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ProductLookupServiceTests {
    private final ProductRepository productRepository = mock(ProductRepository.class);

    @Test
    void returnsLocalProductWithoutCallingProviders() {
        Barcode barcode = Barcode.parse("4006381333931");
        Product localProduct = new Product("Local", "MANUAL", BaseUnit.GRAM);
        localProduct.setUserEdited(true);
        ProductProvider provider = mockProvider("open-food-facts");
        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.of(localProduct));

        ProductLookupResult result = service(List.of(provider), List.of("open-food-facts"),
                CircuitBreakerRegistry.ofDefaults()).lookup(barcode);

        ProductLookupResult.Found found = assertInstanceOf(ProductLookupResult.Found.class, result);
        assertEquals(localProduct, found.product());
        assertEquals(false, found.newlyFetched());
        assertEquals(true, found.product().isUserEdited());
        verify(provider, never()).findByBarcode(barcode);
    }

    @Test
    void checksProvidersInConfiguredOrderAndSavesTheFirstMatch() {
        Barcode barcode = Barcode.parse("4006381333931");
        ProductProvider first = mockProvider("first");
        ProductProvider second = mockProvider("second");
        Product fetchedProduct = new Product("Fetched", "SECOND", BaseUnit.GRAM);
        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.empty());
        when(first.findByBarcode(barcode)).thenReturn(Optional.empty());
        when(second.findByBarcode(barcode)).thenReturn(Optional.of(fetchedProduct));
        when(productRepository.save(fetchedProduct)).thenReturn(fetchedProduct);

        ProductLookupResult result = service(List.of(second, first), List.of("first", "second"),
                CircuitBreakerRegistry.ofDefaults()).lookup(barcode);

        ProductLookupResult.Found found = assertInstanceOf(ProductLookupResult.Found.class, result);
        assertEquals(fetchedProduct, found.product());
        assertEquals(true, found.newlyFetched());
        assertEquals(barcode, fetchedProduct.getBarcode());
        verify(productRepository).save(fetchedProduct);
        verify(second).findByBarcode(barcode);
    }

    @Test
    void returnsNotFoundWhenAProviderReportsAMiss() {
        Barcode barcode = Barcode.parse("4006381333931");
        ProductProvider provider = mockProvider("open-food-facts");
        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.empty());
        when(provider.findByBarcode(barcode)).thenReturn(Optional.empty());

        ProductLookupResult result = service(List.of(provider), List.of("open-food-facts"),
                CircuitBreakerRegistry.ofDefaults()).lookup(barcode);

        assertInstanceOf(ProductLookupResult.NotFound.class, result);
    }

    @Test
    void returnsErrorWhenEveryProviderFails() {
        Barcode barcode = Barcode.parse("4006381333931");
        ProductProvider provider = mockProvider("open-food-facts");
        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.empty());
        when(provider.findByBarcode(barcode)).thenThrow(
                new ProviderUnavailableException("Service unavailable", new RuntimeException()));

        ProductLookupResult result = service(List.of(provider), List.of("open-food-facts"),
                CircuitBreakerRegistry.ofDefaults()).lookup(barcode);

        assertInstanceOf(ProductLookupResult.Error.class, result);
    }

    @Test
    void anOpenCircuitForOneProviderDoesNotBlockTheNextProvider() {
        Barcode barcode = Barcode.parse("4006381333931");
        AtomicInteger unavailableCalls = new AtomicInteger();
        AtomicInteger notFoundCalls = new AtomicInteger();
        ProductProvider unavailableProvider = new ProductProvider() {
            @Override
            public String name() {
                return "unavailable";
            }

            @Override
            public Optional<Product> findByBarcode(Barcode requestedBarcode) {
                unavailableCalls.incrementAndGet();
                throw new ProviderUnavailableException("Service unavailable", new RuntimeException());
            }
        };
        ProductProvider notFoundProvider = new ProductProvider() {
            @Override
            public String name() {
                return "not-found";
            }

            @Override
            public Optional<Product> findByBarcode(Barcode requestedBarcode) {
                notFoundCalls.incrementAndGet();
                return Optional.empty();
            }
        };
        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.empty());
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowSize(2)
                .minimumNumberOfCalls(2)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofHours(1))
                .recordException(exception -> exception instanceof ProviderUnavailableException)
                .ignoreException(exception -> !(exception instanceof ProviderUnavailableException))
                .build();
        ProductLookupService service = service(
                List.of(unavailableProvider, notFoundProvider),
                List.of("unavailable", "not-found"),
                CircuitBreakerRegistry.of(config));

        service.lookup(barcode);
        service.lookup(barcode);
        ProductLookupResult result = service.lookup(barcode);

        assertInstanceOf(ProductLookupResult.NotFound.class, result);
        assertEquals(2, unavailableCalls.get());
        assertEquals(3, notFoundCalls.get());
    }

    @Test
    void notFoundDoesNotCountAsACircuitBreakerFailure() {
        Barcode barcode = Barcode.parse("4006381333931");
        ProductProvider provider = mockProvider("open-food-facts");
        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.empty());
        when(provider.findByBarcode(barcode)).thenReturn(Optional.empty());
        CircuitBreakerRegistry registry = CircuitBreakerRegistry.of(productionLikeConfig());
        ProductLookupService service = new ProductLookupService(productRepository, List.of(provider),
                properties(List.of("open-food-facts")), registry,
                new UnknownBarcodeCache(Duration.ZERO, Clock.systemUTC()));

        for (int call = 0; call < 10; call++) {
            assertInstanceOf(ProductLookupResult.NotFound.class, service.lookup(barcode));
        }

        CircuitBreaker breaker = registry.circuitBreaker("open-food-facts");
        assertEquals(CircuitBreaker.State.CLOSED, breaker.getState());
        assertEquals(0, breaker.getMetrics().getNumberOfFailedCalls());
        assertEquals(10, breaker.getMetrics().getNumberOfSuccessfulCalls());
        verify(provider, times(10)).findByBarcode(barcode);
    }

    @Test
    void unavailableProviderOpensItsCircuitAndIsThenSkipped() {
        Barcode barcode = Barcode.parse("4006381333931");
        ProductProvider provider = mockProvider("open-food-facts");
        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.empty());
        when(provider.findByBarcode(barcode)).thenThrow(
                new ProviderUnavailableException("Service unavailable", new RuntimeException()));
        CircuitBreakerRegistry registry = CircuitBreakerRegistry.of(productionLikeConfig());
        ProductLookupService service = service(List.of(provider), List.of("open-food-facts"), registry);

        for (int call = 0; call < 7; call++) {
            assertInstanceOf(ProductLookupResult.Error.class, service.lookup(barcode));
        }

        assertEquals(CircuitBreaker.State.OPEN, registry.circuitBreaker("open-food-facts").getState());
        verify(provider, times(5)).findByBarcode(barcode);
    }

    @Test
    void cachesAMissAndSkipsProvidersOnTheNextLookup() {
        Barcode barcode = Barcode.parse("4006381333931");
        ProductProvider provider = mockProvider("open-food-facts");
        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.empty());
        when(provider.findByBarcode(barcode)).thenReturn(Optional.empty());
        ProductLookupService service = service(List.of(provider), List.of("open-food-facts"),
                CircuitBreakerRegistry.ofDefaults());

        service.lookup(barcode);
        ProductLookupResult result = service.lookup(barcode);

        assertInstanceOf(ProductLookupResult.NotFound.class, result);
        verify(provider, times(1)).findByBarcode(barcode);
    }

    @Test
    void doesNotCacheAMissWhenAnotherProviderFailed() {
        Barcode barcode = Barcode.parse("4006381333931");
        ProductProvider failing = mockProvider("failing");
        ProductProvider missing = mockProvider("missing");
        when(productRepository.findByBarcode(barcode)).thenReturn(Optional.empty());
        when(failing.findByBarcode(barcode)).thenThrow(
                new ProviderUnavailableException("Service unavailable", new RuntimeException()));
        when(missing.findByBarcode(barcode)).thenReturn(Optional.empty());
        ProductLookupService service = service(List.of(failing, missing), List.of("failing", "missing"),
                CircuitBreakerRegistry.ofDefaults());

        assertInstanceOf(ProductLookupResult.NotFound.class, service.lookup(barcode));
        service.lookup(barcode);

        verify(missing, times(2)).findByBarcode(barcode);
    }

    @Test
    void localProductWinsOverACachedMiss() {
        Barcode barcode = Barcode.parse("4006381333931");
        ProductProvider provider = mockProvider("open-food-facts");
        Product manualProduct = new Product("Homemade", "MANUAL", BaseUnit.GRAM);
        when(productRepository.findByBarcode(barcode))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(manualProduct));
        when(provider.findByBarcode(barcode)).thenReturn(Optional.empty());
        ProductLookupService service = service(List.of(provider), List.of("open-food-facts"),
                CircuitBreakerRegistry.ofDefaults());

        assertInstanceOf(ProductLookupResult.NotFound.class, service.lookup(barcode));
        ProductLookupResult result = service.lookup(barcode);

        ProductLookupResult.Found found = assertInstanceOf(ProductLookupResult.Found.class, result);
        assertEquals(manualProduct, found.product());
    }

    private static CircuitBreakerConfig productionLikeConfig() {
        return CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofHours(1))
                .recordException(exception -> exception instanceof ProviderUnavailableException)
                .ignoreException(exception -> !(exception instanceof ProviderUnavailableException))
                .build();
    }

    private ProductProvider mockProvider(String name) {
        ProductProvider provider = mock(ProductProvider.class);
        when(provider.name()).thenReturn(name);
        return provider;
    }

    private ProductLookupService service(
            List<ProductProvider> providers, List<String> providerOrder, CircuitBreakerRegistry registry) {
        return new ProductLookupService(productRepository, providers, properties(providerOrder), registry,
                new UnknownBarcodeCache(Duration.ofHours(1), Clock.systemUTC()));
    }

    private static ProductProviderProperties properties(List<String> providerOrder) {
        ProductProviderProperties properties = new ProductProviderProperties();
        properties.setProviderOrder(providerOrder);
        return properties;
    }
}