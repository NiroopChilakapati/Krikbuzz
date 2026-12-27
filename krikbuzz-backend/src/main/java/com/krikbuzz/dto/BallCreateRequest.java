
package com.krikbuzz.dto;

public record BallCreateRequest(
        String batter,
        String bowler,
        Integer runsOffBat,
        Integer extras,
        Boolean wicket,
        Boolean legalDelivery,
        String wicketType,
        String commentary
) {
}
