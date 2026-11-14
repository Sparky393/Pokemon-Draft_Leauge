package com.pokemondraft.leagueportal;

import static org.junit.jupiter.api.Assertions.*;
import com.pokemondraft.leagueportal.entity.*;
import com.pokemondraft.leagueportal.repositories.*;
import com.pokemondraft.leagueportal.services.ScheduleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:resultapproval;DB_CLOSE_DELAY=-1",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional
class ResultApprovalPersistenceTest {
  @Autowired jakarta.persistence.EntityManager entityManager;
  @Autowired ScheduleService schedule;
  @Autowired MatchupRepository matches;
  @Autowired TeamRepository teams;
  @Autowired AppUserRepository users;
  @Autowired com.pokemondraft.leagueportal.controllers.LeagueNotificationController notifications;

  org.springframework.mock.web.MockHttpSession session(AppUser user) {
    var session = new org.springframework.mock.web.MockHttpSession();
    session.setAttribute(com.pokemondraft.leagueportal.services.AuthService.SESSION_USER_ID, user.getId());
    return session;
  }

  @Test void scoreNotificationsFollowApprovalAndDisputeLifecycle() {
    AppUser submitter = users.findByUsername("coach1").orElseThrow();
    Matchup match = matches.findForTeamAndWeek(submitter.getTeamId(), 1).getFirst();
    Long opponentId = submitter.getTeamId().equals(match.getHomeTeamId())
        ? match.getAwayTeamId() : match.getHomeTeamId();
    var coaches = users.findResettableIdentities();
    AppUser opponent = coaches.stream().filter(u -> opponentId.equals(u.getTeamId())).findFirst().orElseThrow();
    AppUser unrelated = coaches.stream().filter(u -> !u.getTeamId().equals(submitter.getTeamId())
        && !u.getTeamId().equals(opponentId)).findFirst().orElseThrow();
    AppUser manager = users.findByUsername("manager").orElseThrow();
    serviceSubmitAndCheck(match, submitter, opponent, unrelated, manager);
  }

  void serviceSubmitAndCheck(Matchup match, AppUser submitter, AppUser opponent,
      AppUser unrelated, AppUser manager) {
    schedule.submitResult(match.getId(), 2, 1, submitter);
    var pending = notifications.myNotifications(session(opponent)).stream()
        .filter(n -> n.id().startsWith("score:")).toList();
    assertEquals(1, pending.size());
    assertEquals("Match score needs your approval", pending.getFirst().title());
    assertEquals("schedule", pending.getFirst().page());
    assertTrue(pending.getFirst().message().contains("2 – 1"));
    for (AppUser u : java.util.List.of(submitter, unrelated, manager))
      assertTrue(notifications.myNotifications(session(u)).stream().noneMatch(n -> n.id().startsWith("score:")));
    String token = match.getSubmissionToken();
    schedule.reviewResult(match.getId(), token, false, opponent);
    assertTrue(notifications.myNotifications(session(opponent)).stream().noneMatch(n -> n.id().startsWith("score:")));
    var disputed = notifications.myNotifications(session(manager)).stream()
        .filter(n -> n.id().startsWith("score:")).toList();
    assertEquals(1, disputed.size());
    assertEquals("Disputed score needs review", disputed.getFirst().title());
    assertNotEquals(pending.getFirst().id(), disputed.getFirst().id());
    schedule.reviewResult(match.getId(), token, true, manager);
    assertTrue(notifications.myNotifications(session(manager)).stream().noneMatch(n -> n.id().startsWith("score:")));
    schedule.clearResult(match.getId());
    schedule.submitResult(match.getId(), 3, 0, submitter);
    var replacement = notifications.myNotifications(session(opponent)).stream()
        .filter(n -> n.id().startsWith("score:")).findFirst().orElseThrow();
    assertNotEquals(pending.getFirst().id(), replacement.id());
    schedule.reviewResult(match.getId(), match.getSubmissionToken(), true, opponent);
    assertTrue(notifications.myNotifications(session(opponent)).stream().noneMatch(n -> n.id().startsWith("score:")));
  }

  @Test void persistedSubmissionOnlyChangesStandingsAfterApproval() {
    Matchup match = matches.findByWeekOrderByIdAsc(1).getFirst();
    Team home = teams.findById(match.getHomeTeamId()).orElseThrow();
    int wins = home.getWins();
    AppUser submitter = new AppUser("submitter", "unused", Role.COACH, match.getHomeTeamId());
    AppUser opponent = new AppUser("opponent", "unused", Role.COACH, match.getAwayTeamId());
    schedule.submitResult(match.getId(), 3, 0, submitter);
    matches.flush();
    assertFalse(matches.findById(match.getId()).orElseThrow().isPlayed());
    assertEquals(wins, teams.findById(home.getId()).orElseThrow().getWins());
    schedule.reviewResult(match.getId(), match.getSubmissionToken(), true, opponent);
    matches.flush();
    assertTrue(matches.findById(match.getId()).orElseThrow().isPlayed());
    assertNull(match.getSubmissionToken());
    entityManager.clear();
    assertEquals(wins + 1, teams.findById(home.getId()).orElseThrow().getWins());
  }
}
