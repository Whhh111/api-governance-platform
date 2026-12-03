package com.gov.platform.controller;

import com.gov.platform.common.PageResult;
import com.gov.platform.common.Result;
import com.gov.platform.entity.Api;
import com.gov.platform.service.ApiService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/apis")
@RequiredArgsConstructor
public class ApiController {

    private final ApiService apiService;

    @GetMapping("/page")
    public Result<PageResult<Api>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Long serviceId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String method,
            @RequestParam(required = false) String keyword) {
        return Result.ok(PageResult.of(apiService.page(current, size, serviceId, status, method, keyword), a -> a));
    }

    @GetMapping("/{id}")
    public Result<Api> get(@PathVariable Long id) {
        return Result.ok(apiService.getById(id));
    }

    @PostMapping
    public Result<Void> create(@RequestBody Api api) {
        api.setId(null);
        api.setCreatedAt(null);
        api.setUpdatedAt(null);
        if (api.getStatus() == null) api.setStatus("draft");
        if (api.getVersion() == null) api.setVersion("v1");
        apiService.save(api);
        return Result.ok();
    }

    @PutMapping
    public Result<Void> update(@RequestBody Api api) {
        apiService.updateById(api);
        return Result.ok();
    }

    @PostMapping("/{id}/publish")
    public Result<Void> publish(@PathVariable Long id) {
        apiService.publish(id);
        return Result.ok();
    }

    @PostMapping("/{id}/deprecate")
    public Result<Void> deprecate(@PathVariable Long id) {
        apiService.deprecate(id);
        return Result.ok();
    }

    @PostMapping("/{id}/offline")
    public Result<Void> offline(@PathVariable Long id) {
        apiService.offline(id);
        return Result.ok();
    }

    @PostMapping("/{id}/restore")
    public Result<Void> restore(@PathVariable Long id) {
        apiService.restore(id);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        apiService.remove(id);
        return Result.ok();
    }
}
