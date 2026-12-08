package com.swiggy.gatewindows.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.swiggy.gatewindows.batches.OptimizationOrchestratorService;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final BusinessModelService businessModelService;
    private final OptimizationOrchestratorService orchestratorService;

    public AnalyticsController(BusinessModelService businessModelService, OptimizationOrchestratorService orchestratorService) {
        this.businessModelService = businessModelService;
        this.orchestratorService = orchestratorService;
    }

    @GetMapping("/business-impact")
    public Map<String, Object> getDefaultImpact() {
        return businessModelService.calculateImpact(new BusinessModelService.Assumptions());
    }

    @PostMapping("/business-impact")
    public Map<String, Object> calculateCustomImpact(@RequestBody BusinessModelService.Assumptions assumptions) {
        return businessModelService.calculateImpact(assumptions);
    }

    @GetMapping("/baseline-comparison")
    public JsonNode baselineComparison(@RequestParam(defaultValue = "NORMAL") String scenario) {
        return orchestratorService.compareBaseline(scenario);
    }
}
