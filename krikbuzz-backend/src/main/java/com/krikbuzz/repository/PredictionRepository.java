package com.krikbuzz.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.krikbuzz.dto.LeaderboardEntryResponse;
import com.krikbuzz.entity.Prediction;

public interface PredictionRepository extends JpaRepository<Prediction, Long> {

    boolean existsByMatchIdAndUserIdAndInningsNumberAndOverNumber(
            Long matchId, Long userId, Integer inningsNumber, Integer overNumber);

    List<Prediction> findByMatchIdAndInningsNumberAndOverNumberAndScoredFalse(
            Long matchId, Integer inningsNumber, Integer overNumber);

    @Query("""
        SELECT new com.krikbuzz.dto.LeaderboardEntryResponse(
            p.user.id,
            p.user.name,
            COALESCE(SUM(p.pointsAwarded), 0),
            COUNT(p.id)
        )
        FROM Prediction p
        WHERE p.match.id = :matchId
        GROUP BY p.user.id, p.user.name
        ORDER BY COALESCE(SUM(p.pointsAwarded), 0) DESC, p.user.name ASC
    """)
    List<LeaderboardEntryResponse> findLeaderboardByMatchId(@Param("matchId") Long matchId);
}