
package com.krikbuzz.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.krikbuzz.dto.InningsResponse;
import com.krikbuzz.entity.Innings;
import com.krikbuzz.repository.InningsRepository;
import com.krikbuzz.service.ScoreboardService;

@Service
@Transactional(readOnly = true)
public class ScoreboardServiceImpl implements ScoreboardService {

    private final InningsRepository inningsRepository;

    public ScoreboardServiceImpl(InningsRepository inningsRepository) {
        this.inningsRepository = inningsRepository;
    }

    @Override
    public InningsResponse getScoreboard(
            String matchKey,
            Integer inningsNumber) {

        Innings innings = inningsRepository
                .findByMatch_MatchKeyAndInningsNumber(
                        matchKey,
                        inningsNumber)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Innings not found"));

        int runs = innings.getRuns();
        int wickets = innings.getWickets();
        int legalBalls = innings.getLegalBalls();

        String overs = (legalBalls / 6) + "." + (legalBalls % 6);

        BigDecimal runRate = legalBalls == 0
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(runs * 6.0 / legalBalls)
                        .setScale(2, RoundingMode.HALF_UP);

        return new InningsResponse(
                matchKey,
                innings.getInningsNumber(),
                innings.getBattingTeam(),
                innings.getBowlingTeam(),
                runs,
                wickets,
                legalBalls,
                overs,
                runRate,
                innings.getCompleted());
    }
}
