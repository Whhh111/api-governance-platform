package com.gov.test.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.gov.test.common.ApiResponse;
import com.gov.test.mapper.ecommerce.BuyerInterestMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.TreeSet;

@RestController
@RequestMapping("/ec/shop/interests")
public class BuyerInterestController {
    private final BuyerInterestMapper mapper;
    private final TransactionTemplate tx;

    public BuyerInterestController(BuyerInterestMapper mapper, @Qualifier("ecommerceTx") TransactionTemplate tx) {
        this.mapper = mapper;
        this.tx = tx;
    }

    @GetMapping
    public Map<String, Object> get(@RequestAttribute("currentUserId") long userId) {
        return preferences(mapper.listCategories(userId));
    }

    @PutMapping
    public Map<String, Object> save(@RequestAttribute("currentUserId") long userId, @RequestBody JsonNode body) {
        JsonNode input = body.path("categoryIds");
        if (!input.isArray()) return ApiResponse.fail("请提交感兴趣的商品分类");
        var distinct = new TreeSet<Long>();
        for (JsonNode id : input) {
            if (!id.isIntegralNumber() || !id.canConvertToLong() || id.longValue() <= 0) {
                return ApiResponse.fail("商品分类编号无效");
            }
            distinct.add(id.longValue());
        }
        List<Long> categoryIds = List.copyOf(distinct);
        return tx.execute(status -> {
            if (mapper.lockBuyer(userId) == null) return ApiResponse.fail("买家账号不存在");
            if (!categoryIds.isEmpty() && mapper.countCategories(categoryIds) != categoryIds.size()) {
                return ApiResponse.fail("部分商品分类已不可用，请刷新后重新选择");
            }
            mapper.deleteCategories(userId);
            if (!categoryIds.isEmpty()) mapper.insertCategories(userId, categoryIds);
            return preferences(categoryIds);
        });
    }

    private static Map<String, Object> preferences(List<Long> categoryIds) {
        return ApiResponse.ok(Map.of("categoryIds", categoryIds));
    }
}
