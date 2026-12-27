
package com.krikbuzz.service;

import java.util.List;

import com.krikbuzz.dto.BallResponse;
import com.krikbuzz.dto.MatchResponse;

public interface MatchService {

    List<MatchResponse> getAllMatches();

    List<BallResponse> getBallsSince(String matchKey, Long sequence);
}
