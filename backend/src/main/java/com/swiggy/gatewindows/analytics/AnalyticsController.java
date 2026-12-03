package com.swiggy.gatewindows.analytics;

import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final BusinessModelService businessModelService;

    public AnalyticsController(BusinessModelService businessModelService) {
        this.businessModelService = businessModelService;
    }

    @GetMapping("/business-impact")
    public Map<String, Object> getDefaultImpact() {
        return businessModelService.calculateImpact(new BusinessModelService.Assumptions());
    }

    @PostMapping("/business-impact")
    public Map<String, Object> calculateCustomImpact(@RequestBody BusinessModelService.Assumptions assumptions) {
        return businessModelService.calculateImpact(assumptions);
    }
}
