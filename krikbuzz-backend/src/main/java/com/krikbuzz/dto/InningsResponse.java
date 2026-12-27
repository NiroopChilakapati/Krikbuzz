
package com.krikbuzz.dto;

import java.math.BigDecimal;

public record InningsResponse(
        String matchKey,
        Integer inningsNumber,
        String battingTeam,
        String bowlingTeam,
        Integer runs,
        Integer wickets,
        Integer legalBalls,
        String overs,
        BigDecimal runRate,
        Boolean completed
) {
}
