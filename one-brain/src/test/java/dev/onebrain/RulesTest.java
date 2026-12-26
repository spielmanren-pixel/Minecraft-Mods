package dev.onebrain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static dev.onebrain.Part.*;
import static org.junit.jupiter.api.Assertions.*;

class RulesTest {
	private final Random random = new Random(7);

	@ParameterizedTest
	@ValueSource(ints = {2, 3, 4})
	void everyControlHasExactlyOneOwner(int players) {
		List<Role> roles = Roles.of(players);
		assertEquals(players, roles.size());
		List<Part> all = roles.stream().flatMap(r -> r.parts().stream()).toList();
		assertEquals(Part.values().length, all.size());
		assertEquals(EnumSet.allOf(Part.class), EnumSet.copyOf(all));
	}

	@Test
	void rolesMatchTheDesign() {
		assertEquals(List.of(WALK, SPRINT, JUMP, SNEAK, HOTBAR, USE), Roles.of(2).get(0).parts());
		assertEquals(List.of(LOOK, ATTACK, INVENTORY), Roles.of(2).get(1).parts());
		assertEquals(List.of(LOOK, ATTACK), Roles.of(3).get(1).parts());
		assertEquals(List.of(HOTBAR, USE, INVENTORY), Roles.of(3).get(2).parts());
		assertEquals(List.of(LOOK, JUMP, SNEAK), Roles.of(4).get(1).parts());
		assertEquals(List.of(ATTACK, HOTBAR), Roles.of(4).get(2).parts());
	}

	@Test
	void onlyTwoToFourPlayers() {
		assertThrows(IllegalArgumentException.class, () -> Roles.of(1));
		assertThrows(IllegalArgumentException.class, () -> Roles.of(5));
	}

	@Test
	void clockSwapsOnTime() {
		Settings s = new Settings();
		s.switchSeconds = 30;
		SwapClock clock = new SwapClock(random);
		clock.restart(s);
		assertEquals(30, clock.seconds());
		for (int i = 0; i < 599; i++) {
			assertFalse(clock.tick());
		}
		assertTrue(clock.tick());
		assertFalse(clock.tick());
	}

	@Test
	void randomTimingStaysInRange() {
		Settings s = new Settings();
		s.switchSeconds = 60;
		s.randomTiming = true;
		SwapClock clock = new SwapClock(random);
		int least = 999;
		int most = 0;
		for (int i = 0; i < 2000; i++) {
			clock.restart(s);
			least = Math.min(least, clock.seconds());
			most = Math.max(most, clock.seconds());
		}
		assertTrue(least >= 30 && least <= 32, "least " + least);
		assertTrue(most <= 90 && most >= 88, "most " + most);
	}

	@Test
	void neverNeverSwaps() {
		Settings s = new Settings();
		s.switchSeconds = Settings.NEVER;
		SwapClock clock = new SwapClock(random);
		clock.restart(s);
		for (int i = 0; i < 100_000; i++) {
			assertFalse(clock.tick());
		}
		assertEquals(-1, clock.seconds());
	}

	@Test
	void countdownShowsEachNumberOnce() {
		Settings s = new Settings();
		s.switchSeconds = 30;
		SwapClock clock = new SwapClock(random);
		clock.restart(s);
		StringBuilder shown = new StringBuilder();
		do {
			int n = clock.countdown(s);
			if (n > 0) {
				shown.append(n);
			}
		} while (!clock.tick());
		assertEquals("54321", shown.toString());
	}

	@ParameterizedTest
	@ValueSource(ints = {2, 3, 4})
	void takingTurnsIsFair(int players) {
		int[][] seen = new int[players][players];
		int[] role = Turns.first(players, random);
		for (int round = 0; round < players; round++) {
			for (int i = 0; i < players; i++) {
				seen[i][role[i]]++;
			}
			role = Turns.next(role, false, random);
		}
		for (int[] mine : seen) {
			assertTrue(Arrays.stream(mine).allMatch(n -> n == 1));
		}
	}

	@ParameterizedTest
	@ValueSource(ints = {2, 3, 4})
	void shufflingAlwaysGivesEveryoneSomethingNew(int players) {
		int[] role = Turns.first(players, random);
		for (int round = 0; round < 500; round++) {
			int[] next = Turns.next(role, true, random);
			for (int i = 0; i < players; i++) {
				assertNotEquals(role[i], next[i]);
			}
			assertEquals(players, Arrays.stream(next).distinct().count());
			role = next;
		}
	}

	@Test
	void mutinyNeedsEveryoneButOne() {
		assertEquals(2, Votes.needed(2));
		assertEquals(2, Votes.needed(3));
		assertEquals(3, Votes.needed(4));
		Votes votes = new Votes();
		UUID a = UUID.randomUUID();
		assertTrue(votes.add(a));
		assertFalse(votes.add(a));
		assertFalse(votes.passed(3));
		votes.add(UUID.randomUUID());
		assertTrue(votes.passed(3));
		assertFalse(votes.passed(4));
	}

	@Test
	void presetsMatchTheDesign() {
		Settings s = new Settings();
		assertEquals(300, s.switchSeconds);
		assertEquals(5, s.countdown);
		assertTrue(s.extras.isEmpty());
		s.players = 4;
		s.apply(Settings.Preset.CHILL, random);
		assertEquals(600, s.switchSeconds);
		assertFalse(s.swapOnDeath);
		s.apply(Settings.Preset.CHAOS, random);
		assertEquals(60, s.switchSeconds);
		assertTrue(s.randomTiming);
		assertTrue(s.extras.size() > 8);
		s.apply(Settings.Preset.NORMAL, random);
		assertTrue(s.extras.isEmpty());
		assertTrue(s.swapOnDeath);
		assertEquals(4, s.players);
	}

	@Test
	void settingsSurviveSavingAndNonsense() {
		Settings s = new Settings();
		s.apply(Settings.Preset.CHAOS, random);
		assertEquals(s.write(), Settings.read(s.write()).write());
		Settings bad = Settings.read("{\"players\":99,\"switchSeconds\":3,\"countdown\":-4,\"often\":\"BOGUS\",\"extras\":[\"HICCUPS\",\"GONE\"]}");
		assertEquals(4, bad.players);
		assertEquals(30, bad.switchSeconds);
		assertEquals(0, bad.countdown);
		assertEquals(Settings.Often.NORMAL, bad.often);
		assertEquals(1, bad.extras.size());
		assertEquals(3, Settings.read("not json").players);
		assertEquals(3, Settings.read("").players);
	}

	@Test
	void awardsGoToTheRightPeople() {
		ReportCard card = new ReportCard();
		assertTrue(card.awards().isEmpty());
		ReportCard.Marks a = card.of(new UUID(0, 1), "Ann");
		ReportCard.Marks b = card.of(new UUID(0, 2), "Ben");
		a.deaths = 2;
		b.deaths = 1;
		b.swings = 10;
		b.hits = 5;
		a.swings = 2;
		a.hits = 2;
		List<ReportCard.Award> awards = card.awards();
		assertEquals(List.of(new ReportCard.Award("Most Deaths Caused", "Ann", "2 deaths"),
				new ReportCard.Award("Best Aim", "Ben", "50% of swings hit something")), awards);
	}
}
