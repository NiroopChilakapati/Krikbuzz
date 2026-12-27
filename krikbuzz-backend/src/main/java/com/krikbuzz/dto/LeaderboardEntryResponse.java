package com.krikbuzz.dto;

public record LeaderboardEntryResponse(
        Long userId,
        String name,
        Long totalPoints,
        Long predictionsCount
) {}