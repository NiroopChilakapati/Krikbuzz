
package com.krikbuzz.dto;

import java.time.LocalDateTime;

import com.krikbuzz.enums.MatchStatus;

public record MatchResponse(
        Long id,
        String matchKey,
        String teamA,
        String teamB,
        String venue,
        MatchStatus status,
        Integer currentInnings,
        LocalDateTime createdAt
) {
}
