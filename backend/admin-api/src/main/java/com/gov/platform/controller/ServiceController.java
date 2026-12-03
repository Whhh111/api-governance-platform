package com.gov.platform.controller;

import com.gov.platform.common.PageResult;
import com.gov.platform.common.BusinessException;
import com.gov.platform.common.Result;
import com.gov.platform.entity.GovService;
import com.gov.platform.service.ServiceService;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/services")
@RequiredArgsConstructor
public class ServiceController {

    private final ServiceService serviceService;

    @GetMapping("/page")
    public Result<PageResult<GovService>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword) {
        return Result.ok(PageResult.of(serviceService.page(current, size, status, keyword), s -> s));
    }

    @GetMapping("/{id}")
    public Result<GovService> get(@PathVariable Long id) {
        return Result.ok(serviceService.getById(id));
    }

    @PostMapping
    public Result<Void> create(@RequestBody GovService s) {
        if (!StringUtils.hasText(s.getName())) throw new BusinessException("请填写服务名");
        s.setId(null);
        s.setCreatedAt(null);
        s.setUpdatedAt(null);
        if (s.getStatus() == null) s.setStatus("managed");
        if (s.getSource() == null) s.setSource("manual");
        serviceService.save(s);
        return Result.ok();
    }

    @PutMapping
    public Result<Void> update(@RequestBody GovService s) {
        serviceService.edit(s);
        return Result.ok();
    }

    @PostMapping("/{id}/claim")
    public Result<Void> claim(@PathVariable Long id, @RequestBody Map<String, String> body) {
        serviceService.claim(id, body.get("ownerTeam"), body.get("description"));
        return Result.ok();
    }

    @PostMapping("/{id}/status")
    public Result<Void> status(@PathVariable Long id, @RequestBody Map<String, String> body) {
        serviceService.changeStatus(id, body.get("status"));
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        serviceService.remove(id);
        return Result.ok();
    }
}
