package com.krikbuzz.controller;

import org.springframework.web.bind.annotation.*;

import com.krikbuzz.dto.AskMatchRequest;
import com.krikbuzz.dto.AskMatchResponse;
import com.krikbuzz.service.AiMatchService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/matches/{matchKey}/ask")
public class AskController {

    private final AiMatchService aiMatchService;

    public AskController(AiMatchService aiMatchService) {
        this.aiMatchService = aiMatchService;
    }

    @PostMapping
    public AskMatchResponse askMatch(
            @PathVariable String matchKey,
            @Valid @RequestBody AskMatchRequest request) {
        return aiMatchService.askTheMatch(matchKey, request.question());
    }
}