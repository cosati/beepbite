package com.beepbite.product;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "beepbite.products")
public class ProductProviderProperties {
    private List<String> providerOrder = new ArrayList<>(List.of("open-food-facts"));
    private Duration unknownBarcodeTtl = Duration.ofHours(24);

    public List<String> getProviderOrder() {
        return providerOrder;
    }

    public void setProviderOrder(List<String> providerOrder) {
        this.providerOrder = new ArrayList<>(providerOrder);
    }

    public Duration getUnknownBarcodeTtl() {
        return unknownBarcodeTtl;
    }

    public void setUnknownBarcodeTtl(Duration unknownBarcodeTtl) {
        this.unknownBarcodeTtl = unknownBarcodeTtl;
    }
}
