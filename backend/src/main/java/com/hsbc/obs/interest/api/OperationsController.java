package com.hsbc.obs.interest.api;

import com.hsbc.obs.interest.persistence.entity.AuditEntity;
import com.hsbc.obs.interest.service.AuditService;
import com.hsbc.obs.interest.service.DashboardService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class OperationsController {

    private final DashboardService dashboard;
    private final AuditService audit;

    public OperationsController(DashboardService dashboard, AuditService audit) {
        this.dashboard = dashboard;
        this.audit = audit;
    }

    @GetMapping("/dashboard/summary")
    public DashboardService.Dashboard summary() {
        return dashboard.summary();
    }

    @GetMapping("/audit")
    public List<AuditEntity> audit(@RequestParam(defaultValue = "100") int limit) {
        return audit.recent(limit);
    }
}
