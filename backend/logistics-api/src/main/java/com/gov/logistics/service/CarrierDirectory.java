package com.gov.logistics.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.gov.cache.RedisReadCache;
import com.gov.logistics.mapper.LogisticsMapper;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class CarrierDirectory {

    private static final TypeReference<List<Map<String, Object>>> ROWS = new TypeReference<>() {};
    private final LogisticsMapper mapper;
    private final RedisReadCache cache;

    public CarrierDirectory(LogisticsMapper mapper, RedisReadCache cache) {
        this.mapper = mapper;
        this.cache = cache;
    }

    public List<Map<String, Object>> enabledCarriers() {
        return cache.get("logistics:carriers", Duration.ofMinutes(5), ROWS, mapper::selectCarriers);
    }
}
