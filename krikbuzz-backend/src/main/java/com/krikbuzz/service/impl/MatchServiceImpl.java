
package com.krikbuzz.service.impl;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.krikbuzz.dto.BallResponse;
import com.krikbuzz.dto.MatchResponse;
import com.krikbuzz.entity.Ball;
import com.krikbuzz.entity.Match;
import com.krikbuzz.repository.BallRepository;
import com.krikbuzz.repository.MatchRepository;
import com.krikbuzz.service.MatchService;

@Service
@Transactional(readOnly = true)
public class MatchServiceImpl implements MatchService {

    private final MatchRepository matchRepository;
    private final BallRepository ballRepository;

    public MatchServiceImpl(
            MatchRepository matchRepository,
            BallRepository ballRepository) {
        this.matchRepository = matchRepository;
        this.ballRepository = ballRepository;
    }

    @Override
    public List<MatchResponse> getAllMatches() {
        return matchRepository.findAll()
                .stream()
                .map(this::mapToMatchResponse)
                .toList();
    }

    @Override
    public List<BallResponse> getBallsSince(
            String matchKey,
            Long sequence) {

        if (!matchRepository.existsByMatchKey(matchKey)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Match not found: " + matchKey);
        }

        return ballRepository
                .findByMatch_MatchKeyAndSeqGreaterThanOrderBySeqAsc(
                        matchKey,
                        sequence)
                .stream()
                .map(this::mapToBallResponse)
                .toList();
    }

    private MatchResponse mapToMatchResponse(Match match) {
        return new MatchResponse(
                match.getId(),
                match.getMatchKey(),
                match.getTeamA(),
                match.getTeamB(),
                match.getVenue(),
                match.getStatus(),
                match.getCurrentInnings(),
                match.getCreatedAt());
    }

    private BallResponse mapToBallResponse(Ball ball) {
        return new BallResponse(
                ball.getId(),
                ball.getSeq(),
                ball.getInnings().getInningsNumber(),
                ball.getOverNumber(),
                ball.getBallNumber(),
                ball.getBatter(),
                ball.getBowler(),
                ball.getRunsOffBat(),
                ball.getExtras(),
                ball.getTotalRuns(),
                ball.getWicket(),
                ball.getLegalDelivery(),
                ball.getWicketType(),
                ball.getCommentary(),
                ball.getCreatedAt());
    }
}
