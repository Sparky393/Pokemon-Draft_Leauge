package com.pokemondraft.leagueportal.entity;

import jakarta.persistence.*;

@Entity
public class Matchup {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private int week;
  private Long homeTeamId;
  private Long awayTeamId;
  private Integer homeScore;
  private Integer awayScore;
  private boolean played;
  private Integer pendingHomeScore;
  private Integer pendingAwayScore;
  private Long submittedByTeamId;
  private String submissionToken;
  private String submissionStatus;

  public Integer getPendingHomeScore() { return pendingHomeScore; }
  public Integer getPendingAwayScore() { return pendingAwayScore; }
  public Long getSubmittedByTeamId() { return submittedByTeamId; }
  public String getSubmissionToken() { return submissionToken; }
  public String getSubmissionStatus() { return submissionStatus; }
  public void submitResult(int home, int away, Long teamId) {
    pendingHomeScore = home;
    pendingAwayScore = away;
    submittedByTeamId = teamId;
    submissionToken = java.util.UUID.randomUUID().toString();
    submissionStatus = "PENDING";
  }
  public void disputeResult() { submissionStatus = "DISPUTED"; }
  public void clearSubmission() {
    pendingHomeScore = null;
    pendingAwayScore = null;
    submittedByTeamId = null;
    submissionToken = null;
    submissionStatus = null;
  }
  public java.util.Map<String, Object> submissionView() {
    java.util.Map<String, Object> view = new java.util.LinkedHashMap<>();
    view.put("pendingHomeScore", pendingHomeScore);
    view.put("pendingAwayScore", pendingAwayScore);
    view.put("submittedByTeamId", submittedByTeamId);
    view.put("submissionToken", submissionToken);
    view.put("submissionStatus", submissionStatus);
    return view;
  }

  public Matchup() {}

  public Matchup(int week, Long homeTeamId, Long awayTeamId) {
    this.week = week;
    this.homeTeamId = homeTeamId;
    this.awayTeamId = awayTeamId;
  }

  public Long getId() {
    return id;
  }

  public int getWeek() {
    return week;
  }

  public void setWeek(int v) {
    week = v;
  }

  public Long getHomeTeamId() {
    return homeTeamId;
  }

  public void setHomeTeamId(Long v) {
    homeTeamId = v;
  }

  public Long getAwayTeamId() {
    return awayTeamId;
  }

  public void setAwayTeamId(Long v) {
    awayTeamId = v;
  }

  public Integer getHomeScore() {
    return homeScore;
  }

  public void setHomeScore(Integer v) {
    homeScore = v;
  }

  public Integer getAwayScore() {
    return awayScore;
  }

  public void setAwayScore(Integer v) {
    awayScore = v;
  }

  public boolean isPlayed() {
    return played;
  }

  public void setPlayed(boolean v) {
    played = v;
  }
}
