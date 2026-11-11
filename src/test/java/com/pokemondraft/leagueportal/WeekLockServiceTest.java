package com.pokemondraft.leagueportal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.pokemondraft.leagueportal.entity.*;
import com.pokemondraft.leagueportal.repositories.*;
import com.pokemondraft.leagueportal.services.WeekLockService;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class WeekLockServiceTest {
  private final WeekLockRepository locks = mock(WeekLockRepository.class);
  private final MatchupRepository matchups = mock(MatchupRepository.class);
  private final WeekLockService service = new WeekLockService(locks, matchups);

  @Test
  void completedWeekCanBeLockedThenProtected() {
    List<Matchup> games = new ArrayList<>();
    for (int i = 0; i < 8; i++) {
      Matchup game = new Matchup(1, (long) i + 1, (long) i + 9);
      game.setPlayed(true);
      game.setHomeScore(i % 2 == 0 ? 3 : 0);
      game.setAwayScore(i % 2 == 0 ? 0 : 3);
      games.add(game);
    }
    when(matchups.findByWeekOrderByIdAsc(1)).thenReturn(games);
    service.setLocked(1, true);
    verify(locks).save(argThat(row -> row.getWeek() == 1 && row.isLocked()));

    when(locks.findById(1)).thenReturn(Optional.of(new WeekLock(1, true)));
    ResponseStatusException error =
        assertThrows(ResponseStatusException.class, () -> service.requireEditable(1));
    assertEquals(HttpStatus.CONFLICT, error.getStatusCode());

    service.setLocked(1, false);
    verify(locks).save(argThat(row -> row.getWeek() == 1 && !row.isLocked()));
  }

  @Test
  void cannotLockUnfinishedWeekOrBye() {
    when(matchups.findByWeekOrderByIdAsc(2)).thenReturn(List.of(new Matchup(2, 1L, 2L)));
    assertEquals(
        HttpStatus.CONFLICT,
        assertThrows(ResponseStatusException.class, () -> service.setLocked(2, true))
            .getStatusCode());
    assertEquals(
        HttpStatus.BAD_REQUEST,
        assertThrows(ResponseStatusException.class, () -> service.setLocked(4, true))
            .getStatusCode());
    verify(locks, never()).save(any());
  }

  @Test
  void cannotEditOlderResultsUnderLockedPlayoffWeeks() {
    when(locks.findById(14)).thenReturn(Optional.of(new WeekLock(14, true)));
    assertEquals(
        HttpStatus.CONFLICT,
        assertThrows(ResponseStatusException.class, () -> service.requireEditable(2))
            .getStatusCode());
    assertDoesNotThrow(() -> service.requireEditable(15));
  }

  @Test
  void noLocksExistUntilCommissionerSetsThem() {
    assertFalse(service.isLocked(1));
    assertEquals(16, service.statuses().size());
  }

  @Test
  void cannotLockWeekWithInvalidRegularSeasonScores() {
    List<Matchup> games = new ArrayList<>();
    for (int i = 0; i < 8; i++) {
      Matchup game = new Matchup(1, (long) i + 1, (long) i + 9);
      game.setPlayed(true);
      game.setHomeScore(i == 0 ? 3 : 2);
      game.setAwayScore(0);
      games.add(game);
    }
    when(matchups.findByWeekOrderByIdAsc(1)).thenReturn(games);
    assertEquals(
        HttpStatus.CONFLICT,
        assertThrows(ResponseStatusException.class, () -> service.setLocked(1, true))
            .getStatusCode());
    verify(locks, never()).save(any());
  }
  @ParameterizedTest
  @CsvSource({"3,0,false", "0,3,false", "2,0,true", "0,2,true", "2,1,true", "1,2,true"})
  void playoffLocksKeepBestOfThreeRules(int home, int away, boolean valid) {
    List<Matchup> games = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      Matchup game = new Matchup(14, (long) i + 1, (long) i + 9);
      game.setPlayed(true);
      game.setHomeScore(home);
      game.setAwayScore(away);
      games.add(game);
    }
    when(matchups.findByWeekOrderByIdAsc(14)).thenReturn(games);
    if (valid) {
      assertDoesNotThrow(() -> service.setLocked(14, true));
      verify(locks).save(argThat(row -> row.getWeek() == 14 && row.isLocked()));
    } else {
      assertEquals(HttpStatus.CONFLICT,
          assertThrows(ResponseStatusException.class, () -> service.setLocked(14, true)).getStatusCode());
      verify(locks, never()).save(any());
    }
  }

}
