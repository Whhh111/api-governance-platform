package com.gov.platform.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gov.platform.common.BusinessException;
import com.gov.platform.entity.Api;
import com.gov.platform.entity.GovService;
import com.gov.platform.mapper.ApiMapper;
import com.gov.platform.mapper.ServiceMapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ApiService extends ServiceImpl<ApiMapper, Api> {

    private final ServiceMapper serviceMapper;

    public ApiService(ServiceMapper serviceMapper) {
        this.serviceMapper = serviceMapper;
    }

    public IPage<Api> page(int current, int size, Long serviceId, String status, String method, String keyword) {
        LambdaQueryWrapper<Api> qw = new LambdaQueryWrapper<>();
        qw.eq(serviceId != null, Api::getServiceId, serviceId)
          .eq(StringUtils.hasText(status), Api::getStatus, status)
          .eq(StringUtils.hasText(method), Api::getMethod, method)
          .and(StringUtils.hasText(keyword), w -> w.like(Api::getName, keyword).or().like(Api::getPath, keyword))
          .isNull(Api::getDeletedAt)
          .orderByDesc(Api::getCreatedAt);
        IPage<Api> page = page(new Page<>(current, size), qw);
        page.getRecords().forEach(api -> {
            GovService s = serviceMapper.selectById(api.getServiceId());
            if (s != null) api.setServiceName(s.getName());
        });
        return page;
    }

    public void publish(Long id) {
        Api api = getById(id);
        if (api == null) throw new BusinessException("接口不存在");
        if (!"draft".equals(api.getStatus())) throw new BusinessException("仅 draft 可发布");
        api.setStatus("published");
        updateById(api);
    }

    public void deprecate(Long id) {
        Api api = getById(id);
        if (api == null) throw new BusinessException("接口不存在");
        if (!"published".equals(api.getStatus())) throw new BusinessException("仅 published 可弃用");
        api.setStatus("deprecated");
        api.setDeprecatedAt(LocalDateTime.now());
        updateById(api);
    }

    public void offline(Long id) {
        Api api = getById(id);
        if (api == null) throw new BusinessException("接口不存在");
        api.setStatus("offline");
        updateById(api);
    }

    public void restore(Long id) {
        Api api = getById(id);
        if (api == null) throw new BusinessException("接口不存在");
        api.setStatus("draft");
        api.setDeprecatedAt(null);
        updateById(api);
    }

    public void remove(Long id) {
        Api api = getById(id);
        if (api == null) throw new BusinessException("接口不存在");
        if (!"draft".equals(api.getStatus())) {
            throw new BusinessException("已发布接口不允许物理删除，请先走下线流程");
        }
        removeById(id);
    }
}
