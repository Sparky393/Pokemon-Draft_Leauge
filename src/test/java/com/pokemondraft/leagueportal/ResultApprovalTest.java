package com.pokemondraft.leagueportal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.pokemondraft.leagueportal.entity.*;
import com.pokemondraft.leagueportal.repositories.*;
import com.pokemondraft.leagueportal.services.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ResultApprovalTest {
  final MatchupRepository matches = mock(MatchupRepository.class);
  final TeamRepository teams = mock(TeamRepository.class);
  final WeekLockService locks = mock(WeekLockService.class);
  final ScheduleService service = new ScheduleService(teams, matches, mock(LeagueSettingsRepository.class), locks);
  final Matchup match = new Matchup(1, 1L, 2L);

  ResultApprovalTest() {
    when(matches.findForUpdate(1L)).thenReturn(Optional.of(match));
    when(matches.findAll()).thenReturn(List.of(match));
    Team home = new Team("Home", "Coach", "A", 1);
    Team away = new Team("Away", "Coach", "B", 2);
    org.springframework.test.util.ReflectionTestUtils.setField(home, "id", 1L);
    org.springframework.test.util.ReflectionTestUtils.setField(away, "id", 2L);
    when(teams.findAllMetadata()).thenReturn(List.of(home, away));
  }

  AppUser coach(Long team) {
    AppUser u = new AppUser();
    u.setRole(Role.COACH);
    u.setTeamId(team);
    return u;
  }

  AppUser manager() {
    AppUser u = new AppUser();
    u.setRole(Role.MANAGER);
    return u;
  }

  @Test void submissionDoesNotFinalizeUntilOpponentApproves() {
    service.submitResult(1L, 2, 1, coach(1L));
    assertFalse(match.isPlayed());
    assertNull(match.getHomeScore());
    assertEquals("PENDING", match.getSubmissionStatus());
    verify(teams, never()).saveAll(any());
    String token = match.getSubmissionToken();
    assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class,
        () -> service.reviewResult(1L, token, true, coach(1L))).getStatusCode());
    service.reviewResult(1L, token, true, coach(2L));
    assertTrue(match.isPlayed());
    assertEquals(2, match.getHomeScore());
    assertNull(match.getSubmissionToken());
    assertThrows(ResponseStatusException.class, () -> service.reviewResult(1L, token, true, coach(2L)));
    assertThrows(ResponseStatusException.class, () -> service.submitResult(1L, 0, 3, coach(2L)));
  }

  @Test void unrelatedTeamsInvalidScoresAndDuplicateSubmissionsAreRejected() {
    assertThrows(ResponseStatusException.class, () -> service.submitResult(1L, 2, 1, coach(3L)));
    assertThrows(ResponseStatusException.class, () -> service.submitResult(1L, 2, 0, coach(1L)));
    service.submitResult(1L, 3, 0, coach(2L));
    assertThrows(ResponseStatusException.class, () -> service.submitResult(1L, 0, 3, coach(1L)));
    assertThrows(ResponseStatusException.class, () -> service.reviewResult(1L, "stale", true, coach(1L)));
    assertThrows(ResponseStatusException.class, () -> service.reviewResult(1L, match.getSubmissionToken(), true, coach(3L)));
    assertFalse(match.isPlayed());
  }

  @Test void disputedScoresNeedAdminResolutionAndCanBeCorrected() {
    service.submitResult(1L, 3, 0, coach(1L));
    String token = match.getSubmissionToken();
    service.reviewResult(1L, token, false, coach(2L));
    assertEquals("DISPUTED", match.getSubmissionStatus());
    assertFalse(match.isPlayed());
    assertThrows(ResponseStatusException.class, () -> service.reviewResult(1L, token, true, coach(2L)));
    service.reviewResult(1L, token, true, manager());
    assertTrue(match.isPlayed());
    service.setResult(1L, 1, 2);
    assertEquals(1, match.getHomeScore());
    service.clearResult(1L);
    assertFalse(match.isPlayed());
    assertNull(match.getSubmissionToken());
  }

  @Test void lockedWeeksBlockSubmissionsAndReviews() {
    service.submitResult(1L, 2, 1, coach(1L));
    doThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Locked")).when(locks).requireEditable(1);
    assertThrows(ResponseStatusException.class, () -> service.reviewResult(1L, match.getSubmissionToken(), true, manager()));
    assertThrows(ResponseStatusException.class, () -> service.setResult(1L, 3, 0));
    assertThrows(ResponseStatusException.class, () -> service.clearResult(1L));
    assertFalse(match.isPlayed());
  }
}
