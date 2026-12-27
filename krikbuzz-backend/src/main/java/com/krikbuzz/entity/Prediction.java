package com.krikbuzz.entity;

import java.time.LocalDateTime;

import com.krikbuzz.enums.PredictionBucket;

import jakarta.persistence.*;

@Entity
@Table(
    name = "predictions",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_prediction_match_user_innings_over",
            columnNames = {"match_id", "user_id", "innings_number", "over_number"}
        )
    }
)
public class Prediction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_id", nullable = false)
    private Match match;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "innings_number", nullable = false)
    private Integer inningsNumber;

    @Column(name = "over_number", nullable = false)
    private Integer overNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PredictionBucket bucket;

    @Column(nullable = false)
    private Integer pointsAwarded = 0;

    @Column(nullable = false)
    private Boolean scored = false;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Prediction() {
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (pointsAwarded == null) {
            pointsAwarded = 0;
        }
        if (scored == null) {
            scored = false;
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Match getMatch() { return match; }
    public void setMatch(Match match) { this.match = match; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public Integer getInningsNumber() { return inningsNumber; }
    public void setInningsNumber(Integer inningsNumber) { this.inningsNumber = inningsNumber; }

    public Integer getOverNumber() { return overNumber; }
    public void setOverNumber(Integer overNumber) { this.overNumber = overNumber; }

    public PredictionBucket getBucket() { return bucket; }
    public void setBucket(PredictionBucket bucket) { this.bucket = bucket; }

    public Integer getPointsAwarded() { return pointsAwarded; }
    public void setPointsAwarded(Integer pointsAwarded) { this.pointsAwarded = pointsAwarded; }

    public Boolean getScored() { return scored; }
    public void setScored(Boolean scored) { this.scored = scored; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}