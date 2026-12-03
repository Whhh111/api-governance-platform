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
        apiService.create(api);
        return Result.ok();
    }

    @PutMapping
    public Result<Void> update(@RequestBody Api api) {
        apiService.edit(api);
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

    @GetMapping("/{id}/offline-impact")
    public Result<ApiService.OfflineImpact> offlineImpact(@PathVariable Long id) {
        return Result.ok(apiService.offlineImpact(id));
    }

    @PostMapping("/{id}/offline")
    public Result<Void> offline(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean confirmed) {
        apiService.offline(id, confirmed);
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
