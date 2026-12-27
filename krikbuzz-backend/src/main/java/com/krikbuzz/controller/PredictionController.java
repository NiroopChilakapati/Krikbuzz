package com.krikbuzz.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.krikbuzz.dto.LeaderboardEntryResponse;
import com.krikbuzz.dto.PredictionRequest;
import com.krikbuzz.dto.PredictionResponse;
import com.krikbuzz.service.PredictionService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/matches/{matchKey}")
public class PredictionController {

    private final PredictionService predictionService;

    public PredictionController(PredictionService predictionService) {
        this.predictionService = predictionService;
    }

    @PostMapping("/predictions")
    @ResponseStatus(HttpStatus.CREATED)
    public PredictionResponse submitPrediction(
            @PathVariable String matchKey,
            @Valid @RequestBody PredictionRequest request,
            Authentication authentication) {
        return predictionService.submitPrediction(matchKey, authentication.getName(), request);
    }

    @GetMapping("/leaderboard")
    public List<LeaderboardEntryResponse> getLeaderboard(@PathVariable String matchKey) {
        return predictionService.getLeaderboard(matchKey);
    }
}