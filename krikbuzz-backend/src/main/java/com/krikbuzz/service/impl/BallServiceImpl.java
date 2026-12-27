package com.krikbuzz.service.impl;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.krikbuzz.dto.BallCreateRequest;
import com.krikbuzz.dto.BallResponse;
import com.krikbuzz.entity.Ball;
import com.krikbuzz.entity.Innings;
import com.krikbuzz.entity.Match;
import com.krikbuzz.repository.BallRepository;
import com.krikbuzz.repository.InningsRepository;
import com.krikbuzz.repository.MatchRepository;
import com.krikbuzz.service.BallService;

@Service
public class BallServiceImpl implements BallService {

    private static final int MAX_WICKETS = 10;
    private static final int MAX_LEGAL_BALLS = 120;

    private final MatchRepository matchRepository;
    private final InningsRepository inningsRepository;
    private final BallRepository ballRepository;

    public BallServiceImpl(
            MatchRepository matchRepository,
            InningsRepository inningsRepository,
            BallRepository ballRepository) {

        this.matchRepository = matchRepository;
        this.inningsRepository = inningsRepository;
        this.ballRepository = ballRepository;
    }

    @Override
    @Transactional
    public BallResponse recordBall(
            String matchKey,
            Integer inningsNumber,
            BallCreateRequest request) {

        Match match = matchRepository.findByMatchKey(matchKey)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Match not found"));

        Innings innings = inningsRepository
                .findByMatch_MatchKeyAndInningsNumber(
                        matchKey, inningsNumber)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Innings not found"));

        int runsOffBat = request.runsOffBat() == null
                ? 0 : request.runsOffBat();

        int extras = request.extras() == null
                ? 0 : request.extras();

        boolean wicket = Boolean.TRUE.equals(request.wicket());
        boolean legalDelivery = request.legalDelivery() == null
                || request.legalDelivery();

        if (runsOffBat < 0 || extras < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Runs and extras cannot be negative");
        }

        Long sequence = ballRepository
                .findFirstByMatch_MatchKeyOrderBySeqDesc(matchKey)
                .map(ball -> ball.getSeq() + 1)
                .orElse(1L);

        int currentRuns = innings.getRuns() == null ? 0 : innings.getRuns();
        int currentWickets = innings.getWickets() == null ? 0 : innings.getWickets();
        int legalBallsBefore = innings.getLegalBalls() == null ? 0 : innings.getLegalBalls();

        Ball ball = new Ball();
        ball.setMatch(match);
        ball.setInnings(innings);
        ball.setSeq(sequence);
        ball.setOverNumber((legalBallsBefore / 6) + 1);
        ball.setBallNumber((legalBallsBefore % 6) + 1);
        ball.setBatter(request.batter());
        ball.setBowler(request.bowler());
        ball.setRunsOffBat(runsOffBat);
        ball.setExtras(extras);
        ball.setTotalRuns(runsOffBat + extras);
        ball.setWicket(wicket);
        ball.setLegalDelivery(legalDelivery);
        ball.setWicketType(request.wicketType());
        ball.setCommentary(request.commentary());

        int newRuns = currentRuns + runsOffBat + extras;
        int newWickets = wicket ? currentWickets + 1 : currentWickets;
        int newLegalBalls = legalDelivery ? legalBallsBefore + 1 : legalBallsBefore;

        innings.setRuns(newRuns);
        innings.setWickets(newWickets);
        innings.setLegalBalls(newLegalBalls);

        boolean inningsCompleted = newWickets >= MAX_WICKETS || newLegalBalls >= MAX_LEGAL_BALLS;
        if (!inningsCompleted && Integer.valueOf(2).equals(inningsNumber)) {
            inningsCompleted = inningsRepository
                    .findByMatch_MatchKeyAndInningsNumber(matchKey, 1)
                    .map(first -> first.getRuns() != null && newRuns > first.getRuns())
                    .orElse(false);
        }
        if (inningsCompleted) {
            innings.setCompleted(true);
        }

        if (!Integer.valueOf(inningsNumber).equals(match.getCurrentInnings())) {
            match.setCurrentInnings(inningsNumber);
            matchRepository.save(match);
        }

        inningsRepository.save(innings);
        Ball savedBall = ballRepository.save(ball);

        return new BallResponse(
                savedBall.getId(),
                savedBall.getSeq(),
                innings.getInningsNumber(),
                savedBall.getOverNumber(),
                savedBall.getBallNumber(),
                savedBall.getBatter(),
                savedBall.getBowler(),
                savedBall.getRunsOffBat(),
                savedBall.getExtras(),
                savedBall.getTotalRuns(),
                savedBall.getWicket(),
                savedBall.getLegalDelivery(),
                savedBall.getWicketType(),
                savedBall.getCommentary(),
                savedBall.getCreatedAt());
    }
}