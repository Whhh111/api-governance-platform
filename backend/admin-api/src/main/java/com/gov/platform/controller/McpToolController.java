package com.gov.platform.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gov.platform.common.PageResult;
import com.gov.platform.common.Result;
import com.gov.platform.entity.Api;
import com.gov.platform.entity.McpTool;
import com.gov.platform.mapper.ApiMapper;
import com.gov.platform.mapper.McpToolMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/tools")
@RequiredArgsConstructor
public class McpToolController {

    private final McpToolMapper mapper;
    private final ApiMapper apiMapper;

    @GetMapping("/page")
    public Result<PageResult<McpTool>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String mode,
            @RequestParam(required = false) String keyword) {
        LambdaQueryWrapper<McpTool> qw = new LambdaQueryWrapper<>();
        qw.eq(StringUtils.hasText(mode), McpTool::getMode, mode)
          .like(StringUtils.hasText(keyword), McpTool::getToolName, keyword)
          .orderByDesc(McpTool::getCreatedAt);
        Page<McpTool> p = mapper.selectPage(new Page<>(current, size), qw);
        p.getRecords().forEach(t -> {
            if (t.getApiId() != null) {
                Api a = apiMapper.selectById(t.getApiId());
                if (a != null) t.setApiName(a.getName());
            }
        });
        return Result.ok(PageResult.of(p, t -> t));
    }

    @GetMapping("/{id}")
    public Result<McpTool> get(@PathVariable Long id) {
        return Result.ok(mapper.selectById(id));
    }

    @PostMapping
    public Result<Void> create(@RequestBody McpTool t) {
        t.setId(null);
        t.setCreatedAt(null);
        t.setUpdatedAt(null);
        if (t.getMode() == null) t.setMode("transparent");
        if (t.getEnabled() == null) t.setEnabled(1);
        if (t.getVersion() == null) t.setVersion("v1");
        mapper.insert(t);
        return Result.ok();
    }

    @PutMapping
    public Result<Void> update(@RequestBody McpTool t) {
        mapper.updateById(t);
        return Result.ok();
    }

    @PostMapping("/{id}/toggle")
    public Result<Void> toggle(@PathVariable Long id) {
        McpTool t = mapper.selectById(id);
        if (t == null) return Result.fail(404, "工具不存在");
        t.setEnabled(t.getEnabled() != null && t.getEnabled() == 1 ? 0 : 1);
        mapper.updateById(t);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        mapper.deleteById(id);
        return Result.ok();
    }
}
