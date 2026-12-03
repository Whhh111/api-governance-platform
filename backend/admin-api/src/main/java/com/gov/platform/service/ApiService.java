package com.gov.platform.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.gov.platform.common.BusinessException;
import com.gov.platform.entity.Api;
import com.gov.platform.entity.ApiRoute;
import com.gov.platform.entity.AuditLog;
import com.gov.platform.entity.Changelog;
import com.gov.platform.entity.GovService;
import com.gov.platform.entity.McpTool;
import com.gov.platform.mapper.ApiMapper;
import com.gov.platform.mapper.ApiRouteMapper;
import com.gov.platform.mapper.AuditLogMapper;
import com.gov.platform.mapper.ChangelogMapper;
import com.gov.platform.mapper.McpToolMapper;
import com.gov.platform.mapper.ServiceMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApiService extends ServiceImpl<ApiMapper, Api> {

    private final ServiceMapper serviceMapper;
    private final ApiRouteMapper routeMapper;
    private final McpToolMapper toolMapper;
    private final AuditLogMapper auditMapper;
    private final ChangelogMapper changelogMapper;

    public IPage<Api> page(int current, int size, Long serviceId, String status, String method, String keyword) {
        LambdaQueryWrapper<Api> qw = new LambdaQueryWrapper<>();
        qw.eq(serviceId != null, Api::getServiceId, serviceId)
          .eq(StringUtils.hasText(status), Api::getStatus, status)
          .eq(StringUtils.hasText(method), Api::getMethod, method)
          .and(StringUtils.hasText(keyword), w -> w.like(Api::getName, keyword).or().like(Api::getPath, keyword))
          .isNull(Api::getDeletedAt)
          .orderByDesc(Api::getCreatedAt);
        IPage<Api> page = page(new Page<>(current, size), qw);
        var serviceIds = page.getRecords().stream().map(Api::getServiceId).distinct().toList();
        if (!serviceIds.isEmpty()) {
            var names = serviceMapper.selectBatchIds(serviceIds).stream()
                    .collect(Collectors.toMap(GovService::getId, GovService::getName));
            page.getRecords().forEach(api -> api.setServiceName(names.get(api.getServiceId())));
        }
        return page;
    }

    @Transactional
    public void create(Api api) {
        requireManagedService(api.getServiceId());
        if (!StringUtils.hasText(api.getName()) || !StringUtils.hasText(api.getMethod())
                || !StringUtils.hasText(api.getPath()) || !api.getPath().startsWith("/")) {
            throw new BusinessException("请填写接口名称、请求方法及以 / 开头的路径");
        }
        api.setId(null);
        api.setCreatedAt(null);
        api.setUpdatedAt(null);
        api.setDeprecatedAt(null);
        api.setDeletedAt(null);
        api.setStatus("draft");
        if (!StringUtils.hasText(api.getVersion())) api.setVersion("v1");
        save(api);
        logChange(api.getId(), "create", "name", null, api.getName(), false);
    }

    @Transactional
    public void edit(Api update) {
        Api before = lockApi(update.getId());
        if (update.getName() != null && !StringUtils.hasText(update.getName())) {
            throw new BusinessException("请填写接口名称");
        }
        if (changed(before.getServiceId(), update.getServiceId())
                || changed(before.getMethod(), update.getMethod())
                || changed(before.getPath(), update.getPath())
                || changed(before.getVersion(), update.getVersion())) {
            throw new BusinessException("修改所属服务、方法、路径或版本时，请新增接口版本");
        }
        update.setServiceId(null);
        update.setMethod(null);
        update.setPath(null);
        update.setVersion(null);
        update.setSource(null);
        update.setStatus(null);
        update.setCreatedAt(null);
        update.setUpdatedAt(null);
        update.setDeprecatedAt(null);
        update.setDeletedAt(null);

        Map<String, String> oldValues = editableFields(before);
        Map<String, String> newValues = editableFields(update);
        newValues.entrySet().removeIf(entry -> !changed(oldValues.get(entry.getKey()), entry.getValue()));
        if (newValues.isEmpty()) return;
        updateById(update);
        newValues.forEach((field, value) -> logChange(before.getId(), "update", field,
                oldValues.get(field), value,
                !"draft".equals(before.getStatus()) && field.endsWith("_schema")));
    }

    @Transactional
    public void publish(Long id) {
        Api api = lockApi(id);
        if (!"draft".equals(api.getStatus())) throw new BusinessException("仅草稿可发布");
        requireManagedService(api.getServiceId());
        changeStatus(api, "publish", "published", null);
    }

    @Transactional
    public void deprecate(Long id) {
        Api api = lockApi(id);
        if (!"published".equals(api.getStatus())) throw new BusinessException("仅已发布接口可弃用");
        changeStatus(api, "deprecate", "deprecated", LocalDateTime.now());
    }

    public OfflineImpact offlineImpact(Long id) {
        Api api = lambdaQuery().eq(Api::getId, id).isNull(Api::getDeletedAt).one();
        if (api == null) throw new BusinessException("接口不存在");
        return offlineImpact(api);
    }

    @Transactional
    public void offline(Long id, boolean confirmed) {
        Api api = lockApi(id);
        if (!"published".equals(api.getStatus()) && !"deprecated".equals(api.getStatus())) {
            throw new BusinessException("仅已发布或已废弃的接口可下线");
        }
        if (!confirmed && offlineImpact(api).requiresConfirmation()) {
            throw new BusinessException("接口仍有关联启用项或近期调用，请查看影响并确认下线");
        }
        routeMapper.update(null, new LambdaUpdateWrapper<ApiRoute>()
                .eq(ApiRoute::getApiId, id).eq(ApiRoute::getStatus, "enabled")
                .set(ApiRoute::getStatus, "disabled"));
        toolMapper.update(null, new LambdaUpdateWrapper<McpTool>()
                .eq(McpTool::getApiId, id).eq(McpTool::getEnabled, 1)
                .set(McpTool::getEnabled, 0));
        changeStatus(api, "offline", "offline", api.getDeprecatedAt());
    }

    @Transactional
    public void restore(Long id) {
        Api api = lockApi(id);
        if (!"offline".equals(api.getStatus())) throw new BusinessException("仅已下线接口可恢复");
        changeStatus(api, "restore", "draft", null);
    }

    @Transactional
    public void remove(Long id) {
        Api api = lockApi(id);
        boolean hasHistory = changelogMapper.exists(new LambdaQueryWrapper<Changelog>()
                .eq(Changelog::getEntityType, "api").eq(Changelog::getEntityId, id)
                .in(Changelog::getAction, "publish", "deprecate", "offline", "restore"));
        if (!"draft".equals(api.getStatus()) || hasHistory) {
            throw new BusinessException("仅从未发布过的草稿接口可删除");
        }
        if (routeMapper.exists(new LambdaQueryWrapper<ApiRoute>().eq(ApiRoute::getApiId, id))
                || toolMapper.exists(new LambdaQueryWrapper<McpTool>().eq(McpTool::getApiId, id))) {
            throw new BusinessException("请先解除接口的路由和工具关联");
        }
        removeById(id);
        logChange(id, "delete", "name", api.getName(), null, false);
    }

    // 关联写入也锁定该行，使下线与新增、启用操作按同一顺序执行。
    public Api lockApi(Long id) {
        if (id == null) throw new BusinessException("请选择接口");
        Api api = lambdaQuery().eq(Api::getId, id).isNull(Api::getDeletedAt).last("FOR UPDATE").one();
        if (api == null) throw new BusinessException("接口不存在");
        return api;
    }

    private void requireManagedService(Long id) {
        if (id == null) throw new BusinessException("请选择所属服务");
        GovService service = serviceMapper.selectOne(new LambdaQueryWrapper<GovService>()
                .eq(GovService::getId, id).isNull(GovService::getDeletedAt).last("FOR UPDATE"));
        if (service == null || !"managed".equals(service.getStatus())) {
            throw new BusinessException("仅已纳管服务可新增或发布接口");
        }
    }

    private OfflineImpact offlineImpact(Api api) {
        long routes = routeMapper.selectCount(new LambdaQueryWrapper<ApiRoute>()
                .eq(ApiRoute::getApiId, api.getId()).eq(ApiRoute::getStatus, "enabled"));
        long tools = toolMapper.selectCount(new LambdaQueryWrapper<McpTool>()
                .eq(McpTool::getApiId, api.getId()).eq(McpTool::getEnabled, 1));
        LocalDateTime now = LocalDateTime.now();
        return new OfflineImpact(routes, tools, countCalls(api, now.minusDays(7)), countCalls(api, now.minusDays(30)));
    }

    private long countCalls(Api api, LocalDateTime since) {
        return auditMapper.selectCount(new LambdaQueryWrapper<AuditLog>()
                .eq(AuditLog::getMethod, api.getMethod()).eq(AuditLog::getPath, api.getPath())
                .ge(AuditLog::getCreatedAt, since));
    }

    private void changeStatus(Api api, String action, String status, LocalDateTime deprecatedAt) {
        lambdaUpdate().eq(Api::getId, api.getId()).set(Api::getStatus, status)
                .set(Api::getDeprecatedAt, deprecatedAt).update();
        logChange(api.getId(), action, "status", api.getStatus(), status, false);
    }

    private void logChange(Long id, String action, String field, String oldValue, String newValue, boolean breaking) {
        Changelog entry = new Changelog();
        entry.setEntityType("api");
        entry.setEntityId(id);
        entry.setAction(action);
        entry.setField(field);
        entry.setOldValue(oldValue);
        entry.setNewValue(newValue);
        entry.setIsBreaking(breaking ? 1 : 0);
        changelogMapper.insert(entry);
    }

    private static boolean changed(Object previous, Object value) {
        return value != null && !Objects.equals(previous, value);
    }

    private static Map<String, String> editableFields(Api api) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("name", api.getName());
        fields.put("description", api.getDescription());
        fields.put("owner", api.getOwner());
        fields.put("tags", api.getTags());
        fields.put("sla", api.getSla());
        fields.put("params_schema", api.getParamsSchema());
        fields.put("request_schema", api.getRequestSchema());
        fields.put("response_schema", api.getResponseSchema());
        fields.put("error_codes", api.getErrorCodes());
        fields.put("audit_fields", api.getAuditFields());
        return fields;
    }

    public record OfflineImpact(long enabledRoutes, long enabledTools, long calls7d, long calls30d) {
        public boolean requiresConfirmation() {
            return enabledRoutes > 0 || enabledTools > 0 || calls30d > 0;
        }
    }
}
