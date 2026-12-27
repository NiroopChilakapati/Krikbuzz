
package com.krikbuzz.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.krikbuzz.dto.InningsResponse;
import com.krikbuzz.service.ScoreboardService;

@RestController
@RequestMapping("/api/matches")
public class ScoreboardController {

    private final ScoreboardService scoreboardService;

    public ScoreboardController(ScoreboardService scoreboardService) {
        this.scoreboardService = scoreboardService;
    }

    @GetMapping("/{id}/scoreboard")
    public InningsResponse getScoreboard(
            @PathVariable String id,
            @RequestParam(defaultValue = "1") Integer innings) {

        return scoreboardService.getScoreboard(id, innings);
    }
}
