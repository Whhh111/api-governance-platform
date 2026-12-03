package com.gov.platform.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gov.platform.common.PageResult;
import com.gov.platform.common.Result;
import com.gov.platform.common.BusinessException;
import com.gov.platform.entity.Api;
import com.gov.platform.entity.ApiRoute;
import com.gov.platform.mapper.ApiMapper;
import com.gov.platform.mapper.ApiRouteMapper;
import com.gov.platform.service.ApiService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.Objects;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/routes")
@RequiredArgsConstructor
public class ApiRouteController {

    private final ApiRouteMapper mapper;
    private final ApiMapper apiMapper;
    private final ApiService apiService;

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
        var ids = p.getRecords().stream().map(ApiRoute::getApiId).distinct().toList();
        if (!ids.isEmpty()) {
            var names = apiMapper.selectBatchIds(ids).stream()
                    .collect(Collectors.toMap(Api::getId, Api::getName));
            p.getRecords().forEach(route -> route.setApiName(names.get(route.getApiId())));
        }
        return Result.ok(PageResult.of(p, r -> r));
    }

    @GetMapping("/{id}")
    public Result<ApiRoute> get(@PathVariable Long id) {
        return Result.ok(mapper.selectById(id));
    }

    @PostMapping
    @Transactional
    public Result<Void> create(@RequestBody ApiRoute r) {
        r.setId(null);
        r.setCreatedAt(null);
        r.setUpdatedAt(null);
        if (r.getStatus() == null) r.setStatus("enabled");
        if (r.getWeight() == null) r.setWeight(100);
        validateStatus(apiService.lockApi(r.getApiId()), r.getStatus());
        mapper.insert(r);
        return Result.ok();
    }

    @PutMapping
    @Transactional
    public Result<Void> update(@RequestBody ApiRoute r) {
        if (r.getId() == null) throw new BusinessException("请选择要编辑的路由");
        ApiRoute previous = mapper.selectById(r.getId());
        if (previous == null) throw new BusinessException("路由不存在");
        Api target = apiService.lockApi(r.getApiId() == null ? previous.getApiId() : r.getApiId());
        ApiRoute current = mapper.selectOne(new LambdaQueryWrapper<ApiRoute>()
                .eq(ApiRoute::getId, r.getId()).last("FOR UPDATE"));
        if (current == null || !Objects.equals(current.getApiId(), previous.getApiId())) {
            throw new BusinessException("路由已变更，请刷新后重试");
        }
        validateStatus(target, r.getStatus() == null ? current.getStatus() : r.getStatus());
        mapper.updateById(r);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        mapper.deleteById(id);
        return Result.ok();
    }

    private static void validateStatus(Api api, String status) {
        if (!"enabled".equals(status) && !"disabled".equals(status)) {
            throw new BusinessException("无效的路由状态");
        }
        if ("offline".equals(api.getStatus()) && "enabled".equals(status)) {
            throw new BusinessException("已下线接口的路由不能启用");
        }
    }
}
