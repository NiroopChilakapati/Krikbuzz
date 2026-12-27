package com.krikbuzz.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.krikbuzz.entity.Innings;

public interface InningsRepository extends JpaRepository<Innings, Long> {

    List<Innings> findByMatch_IdOrderByInningsNumberAsc(Long matchId);

    Optional<Innings> findByMatch_IdAndInningsNumber(
            Long matchId,
            Integer inningsNumber);

    Optional<Innings> findByMatch_MatchKeyAndInningsNumber(
            String matchKey,
            Integer inningsNumber);

    @Modifying
    @Transactional
    @Query("UPDATE Innings i SET i.runs = 0, i.wickets = 0, i.legalBalls = 0, i.completed = false WHERE i.match.id = :matchId")
    void resetInningsByMatchId(@Param("matchId") Long matchId);
}