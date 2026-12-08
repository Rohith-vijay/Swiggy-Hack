package com.swiggy.gatewindows.simulation;

import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/simulation")
public class SimulationController {

    private final ContinuousSimulationService simulationService;

    public SimulationController(ContinuousSimulationService simulationService) {
        this.simulationService = simulationService;
    }

    @GetMapping("/state")
    public Map<String, Object> state() {
        return simulationService.getState();
    }

    @PostMapping("/start")
    public Map<String, Object> start() {
        return simulationService.start();
    }

    @PostMapping("/pause")
    public Map<String, Object> pause() {
        return simulationService.pause();
    }

    @PostMapping("/speed/{speed}")
    public Map<String, Object> speed(@PathVariable int speed) {
        return simulationService.setSpeed(speed);
    }

    @PostMapping("/tick")
    public Map<String, Object> tick(@RequestParam(defaultValue = "1") int minutes) {
        com.swiggy.gatewindows.batches.OptimizationOrchestratorService.ENGINE_LOCK.lock();
        try {
            Map<String, Object> res = simulationService.getState();
            for (int i = 0; i < Math.min(minutes, 15); i++) {
                res = simulationService.tickOneMinute();
            }
            return res;
        } finally {
            com.swiggy.gatewindows.batches.OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }

    @PostMapping("/spawn-wave")
    public Map<String, Object> spawnWave() {
        com.swiggy.gatewindows.batches.OptimizationOrchestratorService.ENGINE_LOCK.lock();
        try {
            return simulationService.spawnManualWave();
        } finally {
            com.swiggy.gatewindows.batches.OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }

    @PostMapping("/kitchen-delay")
    public Map<String, Object> kitchenDelay() {
        com.swiggy.gatewindows.batches.OptimizationOrchestratorService.ENGINE_LOCK.lock();
        try {
            return simulationService.injectKitchenDelay();
        } finally {
            com.swiggy.gatewindows.batches.OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }

    @PostMapping("/reset")
    public Map<String, Object> reset() {
        com.swiggy.gatewindows.batches.OptimizationOrchestratorService.ENGINE_LOCK.lock();
        try {
            return simulationService.resetContinuousDemo();
        } finally {
            com.swiggy.gatewindows.batches.OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }
}
