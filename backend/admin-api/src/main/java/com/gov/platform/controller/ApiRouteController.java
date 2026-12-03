package com.gov.platform.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gov.platform.common.PageResult;
import com.gov.platform.common.Result;
import com.gov.platform.entity.Api;
import com.gov.platform.entity.ApiRoute;
import com.gov.platform.mapper.ApiMapper;
import com.gov.platform.mapper.ApiRouteMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/routes")
@RequiredArgsConstructor
public class ApiRouteController {

    private final ApiRouteMapper mapper;
    private final ApiMapper apiMapper;

    @GetMapping("/page")
    public Result<PageResult<ApiRoute>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long apiId,
            @RequestParam(required = false) String env) {
        LambdaQueryWrapper<ApiRoute> qw = new LambdaQueryWrapper<>();
        qw.eq(apiId != null, ApiRoute::getApiId, apiId)
          .eq(StringUtils.hasText(env), ApiRoute::getEnv, env)
          .orderByDesc(ApiRoute::getCreatedAt);
        Page<ApiRoute> p = mapper.selectPage(new Page<>(current, size), qw);
        p.getRecords().forEach(r -> {
            Api a = apiMapper.selectById(r.getApiId());
            if (a != null) r.setApiName(a.getName());
        });
        return Result.ok(PageResult.of(p, r -> r));
    }

    @GetMapping("/{id}")
    public Result<ApiRoute> get(@PathVariable Long id) {
        return Result.ok(mapper.selectById(id));
    }

    @PostMapping
    public Result<Void> create(@RequestBody ApiRoute r) {
        r.setId(null);
        r.setCreatedAt(null);
        r.setUpdatedAt(null);
        if (r.getStatus() == null) r.setStatus("enabled");
        if (r.getWeight() == null) r.setWeight(100);
        mapper.insert(r);
        return Result.ok();
    }

    @PutMapping
    public Result<Void> update(@RequestBody ApiRoute r) {
        mapper.updateById(r);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        mapper.deleteById(id);
        return Result.ok();
    }
}
