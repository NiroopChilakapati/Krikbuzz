
package com.krikbuzz.service;

import com.krikbuzz.dto.SimulatorStatusResponse;

public interface MatchSimulatorService {

    SimulatorStatusResponse start(String matchKey);

    SimulatorStatusResponse stop(String matchKey);

    SimulatorStatusResponse getStatus(String matchKey);
}
