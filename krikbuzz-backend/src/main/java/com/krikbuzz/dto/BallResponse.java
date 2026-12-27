
package com.krikbuzz.dto;

import java.time.LocalDateTime;

public record BallResponse(
        Long id,
        Long seq,
        Integer inningsNumber,
        Integer overNumber,
        Integer ballNumber,
        String batter,
        String bowler,
        Integer runsOffBat,
        Integer extras,
        Integer totalRuns,
        Boolean wicket,
        Boolean legalDelivery,
        String wicketType,
        String commentary,
        LocalDateTime createdAt
) {
}
