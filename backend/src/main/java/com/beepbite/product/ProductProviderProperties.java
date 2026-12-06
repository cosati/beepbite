package com.beepbite.product;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "beepbite.products")
public class ProductProviderProperties {
    private List<String> providerOrder = new ArrayList<>(List.of("open-food-facts"));

    public List<String> getProviderOrder() {
        return providerOrder;
    }

    public void setProviderOrder(List<String> providerOrder) {
        this.providerOrder = new ArrayList<>(providerOrder);
    }
}