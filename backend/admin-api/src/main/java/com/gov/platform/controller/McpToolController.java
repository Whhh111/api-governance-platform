package com.gov.platform.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gov.platform.common.PageResult;
import com.gov.platform.common.Result;
import com.gov.platform.common.BusinessException;
import com.gov.platform.entity.Api;
import com.gov.platform.entity.McpTool;
import com.gov.platform.mapper.ApiMapper;
import com.gov.platform.mapper.McpToolMapper;
import com.gov.platform.service.ApiService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.Objects;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/tools")
@RequiredArgsConstructor
public class McpToolController {

    private final McpToolMapper mapper;
    private final ApiMapper apiMapper;
    private final ApiService apiService;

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
        var ids = p.getRecords().stream().map(McpTool::getApiId).filter(Objects::nonNull).distinct().toList();
        if (!ids.isEmpty()) {
            var names = apiMapper.selectBatchIds(ids).stream()
                    .collect(Collectors.toMap(Api::getId, Api::getName));
            p.getRecords().forEach(tool -> tool.setApiName(names.get(tool.getApiId())));
        }
        return Result.ok(PageResult.of(p, t -> t));
    }

    @GetMapping("/{id}")
    public Result<McpTool> get(@PathVariable Long id) {
        return Result.ok(mapper.selectById(id));
    }

    @PostMapping
    @Transactional
    public Result<Void> create(@RequestBody McpTool t) {
        t.setId(null);
        t.setCreatedAt(null);
        t.setUpdatedAt(null);
        if (t.getMode() == null) t.setMode("transparent");
        if (t.getEnabled() == null) t.setEnabled(1);
        if (t.getVersion() == null) t.setVersion("v1");
        validateBinding(lockTarget(t.getApiId()), t.getMode(), t.getEnabled());
        mapper.insert(t);
        return Result.ok();
    }

    @PutMapping
    @Transactional
    public Result<Void> update(@RequestBody McpTool t) {
        McpTool previous = getTool(t.getId());
        Api target = lockTarget(t.getApiId() == null ? previous.getApiId() : t.getApiId());
        McpTool current = lockTool(previous);
        validateBinding(target, t.getMode() == null ? current.getMode() : t.getMode(),
                t.getEnabled() == null ? current.getEnabled() : t.getEnabled());
        mapper.updateById(t);
        return Result.ok();
    }

    @PostMapping("/{id}/toggle")
    @Transactional
    public Result<Void> toggle(@PathVariable Long id) {
        McpTool previous = getTool(id);
        Api target = lockTarget(previous.getApiId());
        McpTool current = lockTool(previous);
        int enabled = current.getEnabled() == 1 ? 0 : 1;
        validateBinding(target, current.getMode(), enabled);
        McpTool update = new McpTool();
        update.setId(id);
        update.setEnabled(enabled);
        mapper.updateById(update);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        mapper.deleteById(id);
        return Result.ok();
    }

    private Api lockTarget(Long id) {
        return id == null ? null : apiService.lockApi(id);
    }

    private McpTool getTool(Long id) {
        if (id == null) throw new BusinessException("请选择工具");
        McpTool tool = mapper.selectById(id);
        if (tool == null) throw new BusinessException(404, "工具不存在");
        return tool;
    }

    private McpTool lockTool(McpTool previous) {
        McpTool current = mapper.selectOne(new LambdaQueryWrapper<McpTool>()
                .eq(McpTool::getId, previous.getId()).last("FOR UPDATE"));
        if (current == null || !Objects.equals(current.getApiId(), previous.getApiId())) {
            throw new BusinessException("工具已变更，请刷新后重试");
        }
        return current;
    }

    private static void validateBinding(Api target, String mode, Integer enabled) {
        if ("transparent".equals(mode) && target == null) throw new BusinessException("透传工具必须关联接口");
        if (enabled != 0 && enabled != 1) throw new BusinessException("无效的工具启用状态");
        if (target != null && "offline".equals(target.getStatus()) && enabled == 1) {
            throw new BusinessException("已下线接口的工具不能启用");
        }
    }
}
