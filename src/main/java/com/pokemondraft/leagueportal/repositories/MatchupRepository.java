package com.pokemondraft.leagueportal.repositories;

import com.pokemondraft.leagueportal.entity.Matchup;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MatchupRepository extends JpaRepository<Matchup, Long> {
  interface ScoreNotice {
    Long getId();
    int getWeek();
    String getHomeTeam();
    String getAwayTeam();
    Integer getHomeScore();
    Integer getAwayScore();
    String getSubmissionToken();
  }

  @org.springframework.data.jpa.repository.Query(
      "select m.id as id, m.week as week, h.name as homeTeam, a.name as awayTeam,"
          + " m.pendingHomeScore as homeScore, m.pendingAwayScore as awayScore,"
          + " m.submissionToken as submissionToken from Matchup m"
          + " join Team h on h.id = m.homeTeamId join Team a on a.id = m.awayTeamId"
          + " where m.week between 1 and 16 and m.played = false"
          + " and m.submissionToken is not null and m.submissionStatus = :status"
          + " and (:teamId is null or ((m.homeTeamId = :teamId or m.awayTeamId = :teamId)"
          + " and m.submittedByTeamId <> :teamId)) order by m.week, m.id")
  List<ScoreNotice> findScoreNotices(Long teamId, String status);

  List<Matchup> findAllByOrderByWeekAscIdAsc();

  long countByPlayedTrue();

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select m from Matchup m where m.id = :id")
  java.util.Optional<Matchup> findForUpdate(Long id);

  @org.springframework.data.jpa.repository.Query(
      "select count(m) > 0 from Matchup m where m.week = :week and (m.homeTeamId = :teamId or"
          + " m.awayTeamId = :teamId)")
  boolean existsForTeamAndWeek(Long teamId, int week);

  List<Matchup> findByWeekOrderByIdAsc(int week);

  @org.springframework.data.jpa.repository.Query(
      "select m from Matchup m where m.week = :week and (m.homeTeamId = :teamId or m.awayTeamId ="
          + " :teamId) order by m.id")
  List<Matchup> findForTeamAndWeek(Long teamId, int week);

  @org.springframework.data.jpa.repository.Query(
      "select m from Matchup m where m.week >= 1 and (:week is null or m.week = :week) and (:teamId"
          + " is null or m.homeTeamId = :teamId or m.awayTeamId = :teamId) order by m.week, m.id")
  List<Matchup> findPublished(Integer week, Long teamId);
}
