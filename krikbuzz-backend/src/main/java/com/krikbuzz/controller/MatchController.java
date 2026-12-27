
package com.krikbuzz.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.krikbuzz.dto.BallResponse;
import com.krikbuzz.dto.MatchResponse;
import com.krikbuzz.service.MatchService;

@RestController
@RequestMapping("/api/matches")
public class MatchController {

    private final MatchService matchService;

    public MatchController(MatchService matchService) {
        this.matchService = matchService;
    }

    @GetMapping
    public List<MatchResponse> getAllMatches() {
        return matchService.getAllMatches();
    }

    @GetMapping("/{id}/balls")
    public List<BallResponse> getBalls(
            @PathVariable String id,
            @RequestParam(defaultValue = "0") Long since) {

        return matchService.getBallsSince(id, since);
    }
}
