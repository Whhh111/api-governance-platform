package com.gov.platform.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gov.platform.common.BusinessException;
import com.gov.platform.entity.Api;
import com.gov.platform.entity.GovService;
import com.gov.platform.mapper.ApiMapper;
import com.gov.platform.mapper.ServiceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ServiceService extends ServiceImpl<ServiceMapper, GovService> {

    private final ApiMapper apiMapper;

    public IPage<GovService> page(int current, int size, String status, String keyword) {
        LambdaQueryWrapper<GovService> qw = new LambdaQueryWrapper<>();
        qw.like(StringUtils.hasText(keyword), GovService::getName, keyword)
          .eq(StringUtils.hasText(status), GovService::getStatus, status)
          .isNull(GovService::getDeletedAt)
          .orderByDesc(GovService::getCreatedAt);
        IPage<GovService> page = page(new Page<>(current, size), qw);
        var ids = page.getRecords().stream().map(GovService::getId).toList();
        if (!ids.isEmpty()) {
            var counts = baseMapper.countAssets(ids).stream()
                    .collect(Collectors.toMap(GovService::getId, Function.identity()));
            page.getRecords().forEach(service -> {
                GovService count = counts.get(service.getId());
                service.setApiCount(count == null ? 0 : count.getApiCount());
                service.setToolCount(count == null ? 0 : count.getToolCount());
            });
        }
        return page;
    }

    public void claim(Long id, String ownerTeam, String description) {
        if (!StringUtils.hasText(ownerTeam)) throw new BusinessException("请填写负责团队");
        boolean claimed = lambdaUpdate().eq(GovService::getId, id)
                .isNull(GovService::getDeletedAt)
                .eq(GovService::getStatus, "discovered")
                .set(GovService::getStatus, "managed")
                .set(GovService::getOwnerTeam, ownerTeam.strip())
                .set(GovService::getClaimedAt, LocalDateTime.now())
                .set(StringUtils.hasText(description), GovService::getDescription, description)
                .update();
        if (!claimed) throw new BusinessException("仅待认领的服务可认领");
    }

    @Transactional
    public void edit(GovService input) {
        if (input.getName() != null && !StringUtils.hasText(input.getName())) {
            throw new BusinessException("请填写服务名");
        }
        GovService service = lockService(input.getId());
        var fields = new LambdaUpdateWrapper<GovService>()
                .eq(GovService::getId, service.getId())
                .set(input.getName() != null, GovService::getName, input.getName())
                .set(input.getDisplayName() != null, GovService::getDisplayName, input.getDisplayName())
                .set(input.getDescription() != null, GovService::getDescription, input.getDescription())
                .set(input.getOwnerTeam() != null, GovService::getOwnerTeam, input.getOwnerTeam())
                .set(input.getLifecycle() != null, GovService::getLifecycle, input.getLifecycle())
                .set(input.getTags() != null, GovService::getTags, input.getTags());
        if (fields.getSqlSet() != null) baseMapper.update(null, fields);
    }

    @Transactional
    public void remove(Long id) {
        lockService(id);
        if (apiMapper.exists(new LambdaQueryWrapper<Api>().eq(Api::getServiceId, id))) {
            throw new BusinessException("服务仍有关联接口，无法删除");
        }
        removeById(id);
    }

    private GovService lockService(Long id) {
        if (id == null) throw new BusinessException("请选择服务");
        GovService service = lambdaQuery().eq(GovService::getId, id)
                .isNull(GovService::getDeletedAt).last("FOR UPDATE").one();
        if (service == null) throw new BusinessException("服务不存在");
        return service;
    }

    public void changeStatus(Long id, String status) {
        if (status == null || !List.of("managed", "stale", "archived").contains(status)) {
            throw new BusinessException("非法状态");
        }
        boolean updated = lambdaUpdate().eq(GovService::getId, id).isNull(GovService::getDeletedAt)
                .set(GovService::getStatus, status).update();
        if (!updated) throw new BusinessException("服务不存在");
    }
}
