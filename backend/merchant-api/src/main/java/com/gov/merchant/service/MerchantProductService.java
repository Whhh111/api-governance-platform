package com.gov.merchant.service;

import com.gov.merchant.mapper.merchant.MerchantMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

@Service
public class MerchantProductService {
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");
    private final MerchantMapper mapper;
    private final ProductCacheOutbox cacheOutbox;

    public MerchantProductService(MerchantMapper mapper, ProductCacheOutbox cacheOutbox) {
        this.mapper = mapper;
        this.cacheOutbox = cacheOutbox;
    }

    public record CreateProduct(String sku, String name, Long categoryId, String brand,
                                BigDecimal price, BigDecimal stock, String status) {}

    @Transactional("merchantTxManager")
    public Long create(Long merchantId, CreateProduct input) {
        String sku = requiredText(input.sku(), 64, "商品编码");
        String name = requiredText(input.name(), 200, "商品名称");
        String categoryName = mapper.findCatalogCategoryName(input.categoryId());
        if (categoryName == null) throw new IllegalArgumentException("请选择有效的商品分类");
        String brand = input.brand() == null ? "" : input.brand().strip();
        if (brand.length() > 64) throw new IllegalArgumentException("品牌不能超过 64 个字符");
        BigDecimal price = validatePrice(input.price());
        int stock = validateStock(input.stock());
        String status = validateStatus(input.status() == null ? "off_sale" : input.status());

        // 两张表在同一个 MySQL 实例，在同一事务中写入商品和商户台账。
        Map<String, Object> product = new HashMap<>();
        product.put("sku", sku);
        product.put("name", name);
        product.put("categoryId", input.categoryId());
        product.put("merchantId", merchantId);
        product.put("brand", brand.isEmpty() ? null : brand);
        product.put("price", price);
        product.put("stock", stock);
        product.put("status", status);
        mapper.insertCatalogProduct(product);
        Long productId = ((Number) product.get("id")).longValue();
        mapper.insertProduct(merchantId, productId, sku, name, categoryName, product.get("brand"), price, stock, 0, status);
        return productId;
    }

    @Transactional("merchantTxManager")
    public long update(Long merchantId, Long id, Map<String, Object> input) {
        var rows = mapper.selectProductUpdateProduct(id, merchantId);
        if (rows.isEmpty()) throw new IllegalArgumentException("商品不存在");
        Map<String, Object> fields = new HashMap<>();
        if (input.containsKey("price")) fields.put("price", validatePrice(decimal(input.get("price"), "售价")));
        if (input.containsKey("stock")) fields.put("stock", validateStock(decimal(input.get("stock"), "库存")));
        if (input.containsKey("status")) fields.put("status", validateStatus(input.get("status")));
        if (fields.isEmpty()) throw new IllegalArgumentException("没有要更新的字段");

        Object catalogId = rows.get(0).get("product_id");
        if (!(catalogId instanceof Number product)) throw new IllegalArgumentException("商品不存在");
        long productId = product.longValue();
        Integer lockedStock = mapper.lockOwnedCatalogProduct(productId, merchantId);
        if (lockedStock == null) throw new IllegalArgumentException("商品不存在");
        if (fields.get("stock") instanceof Integer stock && stock < lockedStock) {
            throw new IllegalArgumentException("库存不能低于待支付订单已锁定的数量");
        }
        mapper.updateOwnedCatalogProduct(fields, productId, merchantId);
        mapper.updateProductFields(fields, id, merchantId);
        return cacheOutbox.enqueue(productId);
    }

    private static String requiredText(String value, int maxLength, String label) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty() || text.length() > maxLength) {
            throw new IllegalArgumentException(label + "须填写，且最多 " + maxLength + " 个字符");
        }
        return text;
    }

    private static BigDecimal decimal(Object value, String label) {
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(label + "必须是有效数字");
        }
    }

    private static BigDecimal validatePrice(BigDecimal price) {
        if (price == null || price.signum() < 0 || price.compareTo(MAX_PRICE) > 0 || price.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("售价须在 0 至 9999999999.99 之间，最多保留两位小数");
        }
        return price;
    }

    private static int validateStock(BigDecimal stock) {
        if (stock == null || stock.signum() < 0) throw new IllegalArgumentException("库存须为非负整数");
        try {
            return stock.intValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("库存必须是有效的整数");
        }
    }

    private static String validateStatus(Object status) {
        if ("on_sale".equals(status)) return "on_sale";
        if ("off_sale".equals(status)) return "off_sale";
        throw new IllegalArgumentException("请选择有效的商品状态");
    }
}
