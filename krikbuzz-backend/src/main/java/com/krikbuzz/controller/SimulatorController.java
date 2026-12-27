package com.krikbuzz.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.krikbuzz.dto.SimulatorStatusResponse;
import com.krikbuzz.service.MatchSimulatorService;

@RestController
@PreAuthorize("hasRole('ADMIN')")
public class SimulatorController {

    private final MatchSimulatorService simulatorService;

    public SimulatorController(MatchSimulatorService simulatorService) {
        this.simulatorService = simulatorService;
    }

    @PostMapping({
            "/api/matches/{matchKey}/simulate",
            "/api/admin/matches/{matchKey}/simulator/start"
    })
    public SimulatorStatusResponse start(@PathVariable String matchKey) {
        return simulatorService.start(matchKey);
    }

    @PostMapping("/api/admin/matches/{matchKey}/simulator/stop")
    public SimulatorStatusResponse stop(@PathVariable String matchKey) {
        return simulatorService.stop(matchKey);
    }

    @GetMapping("/api/admin/matches/{matchKey}/simulator/status")
    public SimulatorStatusResponse status(@PathVariable String matchKey) {
        return simulatorService.getStatus(matchKey);
    }
}