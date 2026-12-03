package com.gov.platform.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gov.platform.common.PageResult;
import com.gov.platform.common.Result;
import com.gov.platform.entity.Consumer;
import com.gov.platform.mapper.ConsumerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/consumers")
@RequiredArgsConstructor
public class ConsumerController {

    private final ConsumerMapper mapper;

    @GetMapping("/page")
    public Result<PageResult<Consumer>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String keyword) {
        LambdaQueryWrapper<Consumer> qw = new LambdaQueryWrapper<>();
        qw.eq(StringUtils.hasText(type), Consumer::getType, type)
          .like(StringUtils.hasText(keyword), Consumer::getName, keyword)
          .orderByDesc(Consumer::getCreatedAt);
        return Result.ok(PageResult.of(mapper.selectPage(new Page<>(current, size), qw), c -> c));
    }

    @GetMapping("/{id}")
    public Result<Consumer> get(@PathVariable Long id) {
        return Result.ok(mapper.selectById(id));
    }

    @PostMapping
    public Result<Void> create(@RequestBody Consumer c) {
        c.setId(null);
        c.setCreatedAt(null);
        c.setUpdatedAt(null);
        if (c.getStatus() == null) c.setStatus("active");
        mapper.insert(c);
        return Result.ok();
    }

    @PutMapping
    public Result<Void> update(@RequestBody Consumer c) {
        mapper.updateById(c);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        mapper.deleteById(id);
        return Result.ok();
    }
}
