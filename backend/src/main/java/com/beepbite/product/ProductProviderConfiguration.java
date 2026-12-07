package com.beepbite.product;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import com.beepbite.product.exception.ProviderUnavailableException;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(ProductProviderProperties.class)
public class ProductProviderConfiguration {
    @Bean
    @Qualifier("openFoodFactsRestClient")
    RestClient openFoodFactsRestClient(
            RestClient.Builder builder,
            @Value("${beepbite.providers.open-food-facts.base-url}") String baseUrl,
            @Value("${beepbite.providers.open-food-facts.user-agent}") String userAgent) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        return builder.clone()
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
                .requestFactory(requestFactory)
                .build();
    }

    @Bean
    UnknownBarcodeCache unknownBarcodeCache(ProductProviderProperties properties) {
        return new UnknownBarcodeCache(properties.getUnknownBarcodeTtl(), Clock.systemUTC());
    }

    @Bean
    CircuitBreakerRegistry productProviderCircuitBreakerRegistry() {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .recordException(exception -> exception instanceof ProviderUnavailableException)
                .ignoreException(exception -> !(exception instanceof ProviderUnavailableException))
                .build();
        return CircuitBreakerRegistry.of(config);
    }
}