package com.gov.merchant.mapper.ecommerce;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Param;

public interface MerchantCatalogMapper {
    List<Map<String, Object>> selectProductSyncProducts(@Param("merchantId") Long merchantId);

    List<Map<String, Object>> listCategories();
}
