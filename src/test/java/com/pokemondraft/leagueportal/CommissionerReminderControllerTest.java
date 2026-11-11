package com.pokemondraft.leagueportal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.pokemondraft.leagueportal.controllers.*;
import com.pokemondraft.leagueportal.entity.*;
import com.pokemondraft.leagueportal.repositories.*;
import com.pokemondraft.leagueportal.services.AuthService;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CommissionerReminderControllerTest {
  private final AuthService auth = mock(AuthService.class);
  private final LeagueSettingsRepository settings = mock(LeagueSettingsRepository.class);
  private final DraftPickRepository picks = mock(DraftPickRepository.class);
  private final MatchupRepository matchups = mock(MatchupRepository.class);
  private final WeekLockRepository locks = mock(WeekLockRepository.class);
  private final TransactionRecordRepository transactions = mock(TransactionRecordRepository.class);
  private final CommissionerReminderController service =
      new CommissionerReminderController(auth, settings, picks, matchups, locks, transactions);

  private LeagueSettings start(int week) {
    LeagueSettings league = new LeagueSettings();
    league.setCurrentWeek(week);
    when(settings.findById(1L)).thenReturn(Optional.of(league));
    return league;
  }

  @Test
  void draftCompletionPromptsForFirstDeadlineWithoutAnyWeekLock() {
    start(1);
    when(picks.count()).thenReturn(160L);
    var notices = service.remindersAt(LocalDate.of(2026, 11, 2));
    assertTrue(notices.stream().anyMatch(n -> n.id().equals("week1:deadline")));
    assertFalse(notices.stream().anyMatch(n -> n.action().equals("lock")));
  }

  @Test
  void allEightResultsPromptForLockButNotWeekAdvance() {
    LeagueSettings league = start(1);
    league.setDraftFinalized(true);
    List<Matchup> games = new ArrayList<>();
    for (int i = 0; i < 8; i++) {
      Matchup g = new Matchup(1, (long) i + 1, (long) i + 9);
      g.setPlayed(true);
      g.setHomeScore(i % 2 == 0 ? 3 : 0);
      g.setAwayScore(i % 2 == 0 ? 0 : 3);
      games.add(g);
    }
    when(matchups.findByWeekOrderByIdAsc(1)).thenReturn(games);
    var notices = service.remindersAt(LocalDate.of(2026, 11, 8));
    assertEquals(List.of("week:1:lock"), notices.stream().map(n -> n.id()).toList());
    assertFalse(notices.stream().anyMatch(n -> n.id().equals("week:1:advance")));
    when(locks.findById(1)).thenReturn(Optional.of(new WeekLock(1, true)));
    notices = service.remindersAt(LocalDate.of(2026, 11, 8));
    assertFalse(notices.stream().anyMatch(n -> n.id().equals("week:1:lock")));
    assertTrue(notices.stream().anyMatch(n -> n.id().equals("week:1:advance")));
    assertTrue(notices.stream().anyMatch(n -> n.id().equals("week:2:deadline")));
  }

  @Test
  void settingNextDeadlineDismissesOnlyDeadlineReminder() {
    LeagueSettings league = start(1);
    when(locks.findById(1)).thenReturn(Optional.of(new WeekLock(1, true)));
    league.setLineupDeadline(LocalDateTime.of(2026, 11, 15, 20, 0));
    var notices = service.remindersAt(LocalDate.of(2026, 11, 11));
    assertTrue(notices.stream().anyMatch(n -> n.id().equals("week:1:advance")));
    assertFalse(notices.stream().anyMatch(n -> n.id().equals("week:2:deadline")));
  }

  @ParameterizedTest
  @CsvSource({"1,2026-11-05T20:00", "2,2026-11-12T20:00", "5,2026-12-03T20:00", "10,2027-01-07T20:00"})
  void savedDeadlineBeforeFirstMatchDayCounts(int week, LocalDateTime deadline) {
    LeagueSettings league = start(week);
    league.setDraftFinalized(true);
    league.setLineupDeadline(deadline);
    assertFalse(service.remindersAt(deadline.toLocalDate()).stream()
        .anyMatch(n -> n.action().equals("deadline")));
  }

  @Test
  void previousWeekDeadlineStillPromptsAfterAdvancing() {
    LeagueSettings league = start(2);
    league.setLineupDeadline(LocalDateTime.of(2026, 11, 5, 20, 0));
    assertEquals(List.of("week:2:deadline"),
        service.remindersAt(LocalDate.of(2026, 11, 11)).stream().map(n -> n.id()).toList());
  }

  @Test
  void nextDeadlineBeforeMatchDayDismissesReminderWhilePreviousWeekLocked() {
    LeagueSettings league = start(1);
    when(locks.findById(1)).thenReturn(Optional.of(new WeekLock(1, true)));
    league.setLineupDeadline(LocalDateTime.of(2026, 11, 12, 20, 0));
    assertEquals(List.of("week:1:advance"),
        service.remindersAt(LocalDate.of(2026, 11, 11)).stream().map(n -> n.id()).toList());
  }

  @Test
  void lockedWeekDoesNotAskForItsMissingDeadline() {
    start(2);
    when(locks.findById(2)).thenReturn(Optional.of(new WeekLock(2, true)));
    var ids = service.remindersAt(LocalDate.of(2026, 11, 17)).stream().map(n -> n.id()).toList();
    assertEquals(List.of("week:2:advance", "week:3:deadline"), ids);
  }

  @Test
  void eachWaiverPeriodPromptsDayBeforeUntilProcessed() {
    start(4);
    assertFalse(
        service.remindersAt(LocalDate.of(2026, 11, 26)).stream()
            .anyMatch(n -> n.id().equals("faab:period:1")));
    assertTrue(
        service.remindersAt(LocalDate.of(2026, 11, 27)).stream()
            .anyMatch(n -> n.id().equals("faab:period:1")));
    when(transactions.countByType("WAIVER_PERIOD_PROCESSED")).thenReturn(1L);
    assertTrue(
        service.remindersAt(LocalDate.of(2026, 11, 30)).stream()
            .anyMatch(n -> n.id().equals("faab:period:2")));
    assertFalse(
        service.remindersAt(LocalDate.of(2026, 11, 30)).stream()
            .anyMatch(n -> n.id().equals("faab:period:1")));
    when(transactions.countByType("WAIVER_PERIOD_PROCESSED")).thenReturn(2L);
    assertFalse(
        service.remindersAt(LocalDate.of(2026, 12, 1)).stream()
            .anyMatch(n -> n.action().equals("faab")));
  }

  @Test
  void noDeadlineForWeekFourByeOrWeekEight() {
    start(4);
    assertFalse(
        service.remindersAt(LocalDate.of(2026, 11, 26)).stream()
            .anyMatch(n -> n.action().equals("deadline")));
    start(8);
    assertFalse(
        service.remindersAt(LocalDate.of(2026, 12, 26)).stream()
            .anyMatch(n -> n.action().equals("deadline")));
  }
}
