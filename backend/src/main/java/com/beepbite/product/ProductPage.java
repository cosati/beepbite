package com.beepbite.product;

import java.util.List;

/** One page of a product list. {@code hasMore} tells whether the next page has products. */
public record ProductPage(List<ProductListItem> items, int page, int size, boolean hasMore) {
}
