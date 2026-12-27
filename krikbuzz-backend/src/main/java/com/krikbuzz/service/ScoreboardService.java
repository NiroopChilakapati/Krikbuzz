
package com.krikbuzz.service;

import com.krikbuzz.dto.InningsResponse;

public interface ScoreboardService {

    InningsResponse getScoreboard(
            String matchKey,
            Integer inningsNumber);
}
