package com.krikbuzz.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import com.krikbuzz.entity.Ball;

public interface BallRepository extends JpaRepository<Ball, Long> {

    List<Ball> findByMatch_MatchKeyAndSeqGreaterThanOrderBySeqAsc(
            String matchKey,
            Long sequence);

    Optional<Ball> findFirstByMatch_MatchKeyOrderBySeqDesc(
            String matchKey);

    boolean existsByMatch_MatchKeyAndSeq(
            String matchKey,
            Long sequence);

    boolean existsByMatchIdAndInningsInningsNumberAndOverNumber(
            Long matchId, Integer inningsNumber, Integer overNumber);

    List<Ball> findByMatchIdAndInningsInningsNumberAndOverNumber(
            Long matchId, Integer inningsNumber, Integer overNumber);

    List<Ball> findByMatchIdOrderBySeqAsc(Long matchId);

    List<Ball> findByMatchIdAndInnings_InningsNumberOrderBySeqAsc(
            Long matchId,
            Integer inningsNumber);

    Optional<Ball> findByMatchIdAndSeq(Long matchId, Long seq);

    @Transactional
    void deleteByMatchId(Long matchId);

}