package com.gov.reconcile.controller;

import com.gov.reconcile.mapper.ReconcileMapper;
import com.gov.reconcile.common.ApiResponse;
import com.gov.reconcile.service.ReconcileService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/rc")
public class ReconcileController {

    private final ReconcileService service;
    private final ReconcileMapper mapper;

    public ReconcileController(ReconcileService service, ReconcileMapper mapper) {
        this.service = service;
        this.mapper = mapper;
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
        return ApiResponse.ok("查询成功", mapper.listDiffs(status, checkType));
    }

    /** 处理差异单 */
    @PostMapping("/diffs/{id}/resolve")
    public Map<String, Object> resolve(@PathVariable Long id, @RequestParam(defaultValue = "resolved") String status) {
        if (!"resolved".equals(status) && !"ignored".equals(status)) return ApiResponse.fail("status 只支持 resolved/ignored");
        int n = mapper.updateDiffStatus(status, id);
        return n > 0 ? ApiResponse.ok("差异单已处理") : ApiResponse.fail("差异单不存在或已处理");
    }

    /** 执行记录 */
    @GetMapping("/runs")
    public Map<String, Object> runs() {
        return ApiResponse.ok("查询成功", mapper.selectRunLogRuns());
    }

    /** 对账总览 */
    @GetMapping("/summary")
    public Map<String, Object> summary() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("openDiffs", mapper.countDiff());
        data.put("errorDiffs", mapper.countDiff2());
        data.put("resolvedDiffs", mapper.countDiff3());
        data.put("lastRun", mapper.selectRunLogSummary());
        data.put("diffByType", mapper.selectDiffSummary());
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
