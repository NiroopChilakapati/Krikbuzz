
package com.krikbuzz.dto;

public record SimulatorStatusResponse(
        String matchKey,
        boolean running,
        String message
) {
}
