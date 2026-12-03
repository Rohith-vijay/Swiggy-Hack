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
        Map<String, Object> res = simulationService.getState();
        for (int i = 0; i < Math.min(minutes, 15); i++) {
            res = simulationService.tickOneMinute();
        }
        return res;
    }

    @PostMapping("/spawn-wave")
    public Map<String, Object> spawnWave() {
        return simulationService.spawnManualWave();
    }

    @PostMapping("/kitchen-delay")
    public Map<String, Object> kitchenDelay() {
        return simulationService.injectKitchenDelay();
    }

    @PostMapping("/reset")
    public Map<String, Object> reset() {
        return simulationService.resetContinuousDemo();
    }
}
