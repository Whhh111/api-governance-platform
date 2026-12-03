package com.gov.cache;

public final class CatalogCacheKeys {
    private CatalogCacheKeys() {}

    public static String product(long productId) {
        return "ecommerce:product:" + productId;
    }
}
