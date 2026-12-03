package com.gov.logistics.adapter;

import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 承运商适配器注册表：业务侧通过 get(code) 拿标准能力，未知编码降级为通用适配器。
 */
@Component
public class CarrierAdapterRegistry {

    private final Map<String, CarrierAdapter> adapters = new HashMap<>();
    private final CarrierAdapter fallback;

    public CarrierAdapterRegistry(List<CarrierAdapter> beans) {
        for (CarrierAdapter a : beans) {
            adapters.put(a.carrierCode(), a);
        }
        this.fallback = new GenericAdapter();
    }

    /** 按 lg_carrier.code 取适配器；未接入的承运商返回通用适配器 */
    public CarrierAdapter get(String carrierCode) {
        if (carrierCode == null || carrierCode.isBlank()) return fallback;
        return adapters.getOrDefault(carrierCode, fallback);
    }

    public boolean supported(String carrierCode) {
        return carrierCode != null && adapters.containsKey(carrierCode);
    }

    /** 通用兜底适配器：新承运商接入前也能出单 */
    static class GenericAdapter extends AbstractMockCarrierAdapter {
        GenericAdapter() {
            super("GENERIC", "通用承运商", "GN", "10.00", "1.50", 72);
        }
    }
}
