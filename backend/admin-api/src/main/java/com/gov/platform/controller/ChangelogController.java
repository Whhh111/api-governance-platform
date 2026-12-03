package com.gov.platform.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.gov.platform.common.PageResult;
import com.gov.platform.common.Result;
import com.gov.platform.entity.Changelog;
import com.gov.platform.mapper.ChangelogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/changelog")
@RequiredArgsConstructor
public class ChangelogController {

    private final ChangelogMapper mapper;

    @GetMapping("/page")
    public Result<PageResult<Changelog>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) Long entityId) {
        LambdaQueryWrapper<Changelog> qw = new LambdaQueryWrapper<>();
        qw.eq(StringUtils.hasText(entityType), Changelog::getEntityType, entityType)
          .eq(entityId != null, Changelog::getEntityId, entityId)
          .orderByDesc(Changelog::getCreatedAt, Changelog::getId);
        return Result.ok(PageResult.of(mapper.selectPage(new Page<>(current, size), qw), c -> c));
    }
}
