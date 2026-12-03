package com.gov.platform.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gov.platform.common.PageResult;
import com.gov.platform.common.Result;
import com.gov.platform.entity.AuditLog;
import com.gov.platform.mapper.AuditLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/audit")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditLogMapper mapper;

    @GetMapping("/page")
    public Result<PageResult<AuditLog>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String chain,
            @RequestParam(required = false) String toolName,
            @RequestParam(required = false) Integer statusCode) {
        LambdaQueryWrapper<AuditLog> qw = new LambdaQueryWrapper<>();
        qw.eq(StringUtils.hasText(chain), AuditLog::getChain, chain)
          .like(StringUtils.hasText(toolName), AuditLog::getToolName, toolName)
          .eq(statusCode != null, AuditLog::getStatusCode, statusCode)
          .orderByDesc(AuditLog::getCreatedAt);
        return Result.ok(PageResult.of(mapper.selectPage(new Page<>(current, size), qw), a -> a));
    }
}
