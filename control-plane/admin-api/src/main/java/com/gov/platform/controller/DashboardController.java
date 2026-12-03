package com.gov.platform.controller;

import com.gov.platform.common.Result;
import com.gov.platform.entity.Changelog;
import com.gov.platform.mapper.*;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final ServiceMapper serviceMapper;
    private final ApiMapper apiMapper;
    private final ApiRouteMapper routeMapper;
    private final McpToolMapper toolMapper;
    private final ConsumerMapper consumerMapper;
    private final AuditLogMapper auditMapper;
    private final ChangelogMapper changelogMapper;

    @Data
    public static class Overview {
        private long services;
        private long managedServices;
        private long discoveredServices;
        private long apis;
        private long publishedApis;
        private long routes;
        private long tools;
        private long consumers;
        private long audit24h;
        private long error24h;
        private List<Map<String, Object>> apiStatus;
        private List<Changelog> recentChanges;
    }

    @GetMapping("/overview")
    public Result<Overview> overview() {
        Overview o = new Overview();
        o.setServices(serviceMapper.selectCount(new LambdaQueryWrapper<com.gov.platform.entity.GovService>()
                .isNull(com.gov.platform.entity.GovService::getDeletedAt)));
        o.setManagedServices(serviceMapper.selectCount(new LambdaQueryWrapper<com.gov.platform.entity.GovService>()
                .eq(com.gov.platform.entity.GovService::getStatus, "managed")));
        o.setDiscoveredServices(serviceMapper.selectCount(new LambdaQueryWrapper<com.gov.platform.entity.GovService>()
                .eq(com.gov.platform.entity.GovService::getStatus, "discovered")));
        o.setApis(apiMapper.selectCount(new LambdaQueryWrapper<com.gov.platform.entity.Api>()
                .isNull(com.gov.platform.entity.Api::getDeletedAt)));
        o.setPublishedApis(apiMapper.selectCount(new LambdaQueryWrapper<com.gov.platform.entity.Api>()
                .eq(com.gov.platform.entity.Api::getStatus, "published")));
        o.setRoutes(routeMapper.selectCount(null));
        o.setTools(toolMapper.selectCount(null));
        o.setConsumers(consumerMapper.selectCount(null));
        o.setAudit24h(auditMapper.selectCount(new LambdaQueryWrapper<com.gov.platform.entity.AuditLog>()
                .ge(com.gov.platform.entity.AuditLog::getCreatedAt, LocalDateTime.now().minusDays(1))));
        o.setError24h(auditMapper.selectCount(new LambdaQueryWrapper<com.gov.platform.entity.AuditLog>()
                .ge(com.gov.platform.entity.AuditLog::getCreatedAt, LocalDateTime.now().minusDays(1))
                .ge(com.gov.platform.entity.AuditLog::getStatusCode, 400)));

        List<Map<String, Object>> status = new ArrayList<>();
        for (String s : List.of("draft", "published", "deprecated", "offline")) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", s);
            m.put("value", apiMapper.selectCount(new LambdaQueryWrapper<com.gov.platform.entity.Api>()
                    .eq(com.gov.platform.entity.Api::getStatus, s)));
            status.add(m);
        }
        o.setApiStatus(status);
        o.setRecentChanges(changelogMapper.selectList(new LambdaQueryWrapper<Changelog>()
                .orderByDesc(Changelog::getCreatedAt).last("limit 8")));
        return Result.ok(o);
    }
}
