package com.krikbuzz.service;

import java.util.List;

import com.krikbuzz.dto.LeaderboardEntryResponse;
import com.krikbuzz.dto.PredictionRequest;
import com.krikbuzz.dto.PredictionResponse;

public interface PredictionService {
    PredictionResponse submitPrediction(String matchKey, String userEmail, PredictionRequest request);
    List<LeaderboardEntryResponse> getLeaderboard(String matchKey);
    void scoreOverIfCompleted(String matchKey, Integer inningsNumber, Integer overNumber);
}