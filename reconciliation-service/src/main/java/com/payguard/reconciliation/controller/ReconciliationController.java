package com.payguard.reconciliation.controller;

import com.payguard.reconciliation.entity.Settlement;
import com.payguard.reconciliation.service.ReconciliationService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reconciliation")
@RequiredArgsConstructor
public class ReconciliationController {

    private final ReconciliationService reconciliationService;

    /**
     * Triggers reconciliation for a date from the API; intended for admin use.
     */
    @PostMapping("/run")
    public ResponseEntity<Settlement> runReconciliation(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {

        LocalDate targetDate = date != null ? date : LocalDate.now().minusDays(1);
        Settlement result = reconciliationService.runReconciliation(targetDate);
        return ResponseEntity.ok(result);
    }

    /**
     * Lists settlements for reconciliation dashboards.
     */
    @GetMapping("/settlements")
    public ResponseEntity<List<Settlement>> getSettlements() {
        return ResponseEntity.ok(reconciliationService.getAllSettlements());
    }

    /**
     * Shows settlement detail data, including discrepancies to investigate.
     */
    @GetMapping("/settlements/{settlementId}")
    public ResponseEntity<Map<String, Object>> getSettlementDetails(
            @PathVariable UUID settlementId) {
        return ResponseEntity.ok(reconciliationService.getSettlementDetails(settlementId));
    }

    /**
     * Reports reconciliation service health and current operating mode.
     */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status() {
        List<Settlement> all = reconciliationService.getAllSettlements();
        Settlement latest = all.isEmpty() ? null : all.get(0);

        return ResponseEntity.ok(Map.of(
                "service", "reconciliation-service",
                "status", "UP",
                "totalSettlements", all.size(),
                "latestSettlementDate", latest != null ? latest.getSettlementDate().toString() : "none",
                "latestStatus", latest != null ? latest.getStatus() : "none"
        ));
    }
}
