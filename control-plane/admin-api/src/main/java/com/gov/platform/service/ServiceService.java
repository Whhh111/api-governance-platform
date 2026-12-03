package com.gov.platform.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gov.platform.common.BusinessException;
import com.gov.platform.entity.GovService;
import com.gov.platform.mapper.ApiMapper;
import com.gov.platform.mapper.McpToolMapper;
import com.gov.platform.mapper.ServiceMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class ServiceService extends ServiceImpl<ServiceMapper, GovService> {

    private final ApiMapper apiMapper;
    private final McpToolMapper toolMapper;

    public ServiceService(ApiMapper apiMapper, McpToolMapper toolMapper) {
        this.apiMapper = apiMapper;
        this.toolMapper = toolMapper;
    }

    public IPage<GovService> page(int current, int size, String status, String keyword) {
        LambdaQueryWrapper<GovService> qw = new LambdaQueryWrapper<>();
        qw.like(StringUtils.hasText(keyword), GovService::getName, keyword)
          .eq(StringUtils.hasText(status), GovService::getStatus, status)
          .isNull(GovService::getDeletedAt)
          .orderByDesc(GovService::getCreatedAt);
        IPage<GovService> page = page(new Page<>(current, size), qw);
        page.getRecords().forEach(s -> {
            s.setApiCount(Math.toIntExact(apiMapper.selectCount(
                    new LambdaQueryWrapper<com.gov.platform.entity.Api>()
                            .eq(com.gov.platform.entity.Api::getServiceId, s.getId()))));
            s.setToolCount(Math.toIntExact(toolMapper.selectCount(
                    new LambdaQueryWrapper<com.gov.platform.entity.McpTool>()
                            .eq(com.gov.platform.entity.McpTool::getApiId, s.getId()))));
        });
        return page;
    }

    public void claim(Long id, String ownerTeam, String description) {
        GovService s = getById(id);
        if (s == null) throw new BusinessException("服务不存在");
        if (!"discovered".equals(s.getStatus())) throw new BusinessException("仅 discovered 状态可认领");
        s.setStatus("managed");
        s.setOwnerTeam(ownerTeam);
        if (StringUtils.hasText(description)) s.setDescription(description);
        updateById(s);
    }

    public void changeStatus(Long id, String status) {
        GovService s = getById(id);
        if (s == null) throw new BusinessException("服务不存在");
        if (!List.of("managed", "stale", "archived").contains(status)) {
            throw new BusinessException("非法状态");
        }
        s.setStatus(status);
        updateById(s);
    }
}
