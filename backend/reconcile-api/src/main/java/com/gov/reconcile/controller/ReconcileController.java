package com.gov.reconcile.controller;

import com.gov.reconcile.common.ApiResponse;
import com.gov.reconcile.service.ReconcileService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/rc")
public class ReconcileController {

    private final ReconcileService service;
    private final JdbcTemplate jdbc;

    public ReconcileController(ReconcileService service, JdbcTemplate jdbc) {
        this.service = service;
        this.jdbc = jdbc;
    }

    /** 手动触发一轮对账 */
    @PostMapping("/run")
    public Map<String, Object> run() {
        try {
            return ApiResponse.ok("对账完成", service.runOnce("manual"));
        } catch (Exception e) {
            return ApiResponse.fail("对账执行失败：" + e.getMessage());
        }
    }

    /** 差异单列表 */
    @GetMapping("/diffs")
    public Map<String, Object> diffs(@RequestParam(required = false) String status,
                                     @RequestParam(required = false) String checkType) {
        StringBuilder sql = new StringBuilder("SELECT * FROM rc_diff WHERE 1=1 ");
        if (status != null && !status.isBlank()) sql.append("AND status='").append(status.replace("'", "")).append("' ");
        if (checkType != null && !checkType.isBlank()) sql.append("AND check_type='").append(checkType.replace("'", "")).append("' ");
        sql.append("ORDER BY id DESC LIMIT 200");
        return ApiResponse.ok("查询成功", jdbc.queryForList(sql.toString()));
    }

    /** 处理差异单 */
    @PostMapping("/diffs/{id}/resolve")
    public Map<String, Object> resolve(@PathVariable Long id, @RequestParam(defaultValue = "resolved") String status) {
        if (!"resolved".equals(status) && !"ignored".equals(status)) return ApiResponse.fail("status 只支持 resolved/ignored");
        int n = jdbc.update("UPDATE rc_diff SET status=?, resolved_at=NOW() WHERE id=? AND status='open'", status, id);
        return n > 0 ? ApiResponse.ok("差异单已处理") : ApiResponse.fail("差异单不存在或已处理");
    }

    /** 执行记录 */
    @GetMapping("/runs")
    public Map<String, Object> runs() {
        return ApiResponse.ok("查询成功", jdbc.queryForList("SELECT * FROM rc_run_log ORDER BY id DESC LIMIT 50"));
    }

    /** 对账总览 */
    @GetMapping("/summary")
    public Map<String, Object> summary() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("openDiffs", jdbc.queryForObject("SELECT COUNT(*) FROM rc_diff WHERE status='open'", Long.class));
        data.put("errorDiffs", jdbc.queryForObject("SELECT COUNT(*) FROM rc_diff WHERE status='open' AND severity='error'", Long.class));
        data.put("resolvedDiffs", jdbc.queryForObject("SELECT COUNT(*) FROM rc_diff WHERE status<>'open'", Long.class));
        data.put("lastRun", jdbc.queryForList("SELECT * FROM rc_run_log ORDER BY id DESC LIMIT 1"));
        data.put("diffByType", jdbc.queryForList("SELECT check_type,status,COUNT(*) AS cnt FROM rc_diff GROUP BY check_type,status"));
        return ApiResponse.ok("查询成功", data);
    }

    /** 每 5 分钟定时对账 */
    @Scheduled(fixedDelayString = "${app.reconcile.cron-fixed-delay-ms:300000}", initialDelay = 60000)
    public void scheduledRun() {
        try {
            service.runOnce("scheduled");
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(ReconcileController.class)
                    .warn("[定时对账] 执行失败: {}", e.getMessage());
        }
    }
}
