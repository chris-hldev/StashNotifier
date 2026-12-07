package dev.sus.track;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemRateTest {
	private static final long TIMEOUT = 180_000;
	private static final long T0 = 1_700_000_000_000L;

	@Test
	void firstBatchAfterBreakIsIgnoredSoTheStartDoesNotSpike() {
		ItemRate r = new ItemRate();
		r.add(5_000, T0, TIMEOUT);
		for (int i = 1; i <= 4; i++) r.add(100, T0 + i * 30_000L, TIMEOUT);
		assertEquals(12_000, r.perHour(), 0.001);
	}

	@Test
	void settlesWithinTwoMinutes() {
		ItemRate r = new ItemRate();
		for (int i = 0; i <= 4; i++) r.add(250, T0 + i * 30_000L, TIMEOUT);
		assertEquals(30_000, r.perHour(), 0.001);
	}

	@Test
	void needsAFewSecondsOfDataBeforeShowingARate() {
		ItemRate r = new ItemRate();
		r.add(10, T0, TIMEOUT);
		r.add(10, T0 + 5_000, TIMEOUT);
		assertEquals(0, r.perHour());
	}

	@Test
	void pausesOnItsOwnAndFreezesTheRate() {
		ItemRate r = new ItemRate();
		for (int i = 0; i <= 4; i++) r.add(100, T0 + i * 30_000L, TIMEOUT);
		double before = r.perHour();
		assertFalse(r.paused(T0 + 130_000, TIMEOUT));
		assertTrue(r.paused(T0 + 120_000 + TIMEOUT + 1, TIMEOUT));
		assertEquals(before, r.perHour());

		long back = T0 + 3_600_000;
		r.add(999, back, TIMEOUT);
		assertEquals(before, r.perHour(), "first batch after the pause is ignored");
		r.add(100, back + 30_000, TIMEOUT);
		assertEquals(12_000, r.perHour(), 0.001);
	}

	@Test
	void onlyTheLastFiveMinutesCount() {
		ItemRate r = new ItemRate();
		long t = T0;
		r.add(1, t, TIMEOUT);
		for (int i = 0; i < 20; i++) r.add(1_000, t += 30_000, TIMEOUT);
		for (int i = 0; i < 10; i++) r.add(100, t += 30_000, TIMEOUT);
		assertEquals(12_000, r.perHour(), 0.001);
	}

	@Test
	void retractRemovesRecentGains() {
		ItemRate r = new ItemRate();
		for (int i = 0; i <= 4; i++) r.add(100, T0 + i * 30_000L, TIMEOUT);
		r.retract(150);
		assertEquals(250 * 30.0, r.perHour(), 0.001);
	}

	@Test
	void saveAndLoadKeepsTheRate() {
		ItemRate r = new ItemRate();
		for (int i = 0; i <= 4; i++) r.add(100, T0 + i * 30_000L, TIMEOUT);
		ItemRate copy = new ItemRate();
		copy.load(r.save());
		assertEquals(r.perHour(), copy.perHour());
		assertTrue(copy.paused(Long.MAX_VALUE / 2, TIMEOUT));
	}

	@Test
	void shownRateWaitsForRefresh() {
		ItemRate r = new ItemRate();
		for (int i = 0; i <= 4; i++) r.add(100, T0 + i * 30_000L, TIMEOUT);
		assertEquals(0, r.shownPerHour());
		r.refresh();
		double shown = r.shownPerHour();
		assertEquals(r.perHour(), shown);
		r.add(5, T0 + 150_000L, TIMEOUT);
		assertEquals(shown, r.shownPerHour());
		ItemRate copy = new ItemRate();
		copy.load(r.save());
		assertEquals(shown, copy.shownPerHour());
	}

	@Test
	void oldSavesWithoutShownUseTheRealRate() {
		ItemRate r = new ItemRate();
		for (int i = 0; i <= 4; i++) r.add(100, T0 + i * 30_000L, TIMEOUT);
		ItemRate.Saved s = r.save();
		s.shown = -1;
		ItemRate copy = new ItemRate();
		copy.load(s);
		assertEquals(r.perHour(), copy.shownPerHour());
	}
}
