package dev.sus.track;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TrackerStateTest {
	private final TrackerState s = TrackerState.get();

	@Test
	void inventoryPickupCountsAsGain() {
		TrackerState.Entry e = s.entry("Test Pickup");
		assertTrue(s.setInventoryCount(e, 64, true, 1000));
		assertEquals(64, e.sessionGain);
		assertEquals(64L, e.total());
	}

	@Test
	void menuOpenChangesDontCount() {
		TrackerState.Entry e = s.entry("Test Menu");
		assertFalse(s.setInventoryCount(e, 640, false, 1000));
		assertEquals(0, e.sessionGain);
		assertEquals(640, e.invCount);
	}

	@Test
	void movingInventoryIntoSackIsNotCountedTwice() {
		TrackerState.Entry e = s.entry("Test Move");
		s.setSackTotal("Test Move", 1000, 0);
		s.setInventoryCount(e, 100, true, 1000);
		s.setInventoryCount(e, 0, true, 2000);
		boolean gain = s.applySackDelta("Test Move", 100, 5000);
		assertFalse(gain);
		assertEquals(100, e.sessionGain);
		assertEquals(1100L, e.total());
	}

	@Test
	void sackGainsAfterMoveWindowCountAgain() {
		TrackerState.Entry e = s.entry("Test Expire");
		s.setInventoryCount(e, 10, false, 0);
		s.setInventoryCount(e, 0, true, 1000);
		assertTrue(s.applySackDelta("Test Expire", 10, 1000 + 10 * 60_000));
		assertEquals(10, e.sessionGain);
	}

	@Test
	void takingItemsOutOfSacksIsNotAGain() {
		TrackerState.Entry e = s.entry("Test Withdraw");
		s.setSackTotal("Test Withdraw", 500, 0);
		s.applySackDelta("Test Withdraw", -64, 1000);
		assertFalse(s.setInventoryCount(e, 64, true, 2000));
		assertEquals(0, e.sessionGain);
	}

	@Test
	void withdrawMessageArrivingLateUndoesTheGain() {
		TrackerState.Entry e = s.entry("Test Late Withdraw");
		s.setSackTotal("Test Late Withdraw", 500, 0);
		assertTrue(s.setInventoryCount(e, 64, true, 1000));
		assertEquals(64, e.sessionGain);
		s.applySackDelta("Test Late Withdraw", -64, 20_000);
		assertEquals(0, e.sessionGain);
	}

	@Test
	void eachItemHasItsOwnTimer() {
		TrackerState.Entry silk = s.entry("Test Silk");
		TrackerState.Entry flint = s.entry("Test Flint");
		long t = 1_700_000_000_000L;
		for (int i = 0; i <= 4; i++, t += 30_000) {
			s.applySackDelta("Test Silk", 10, t);
			s.applySackDelta("Test Flint", 100, t);
		}
		double flintRate = s.ratePerHour(flint);
		for (int i = 0; i < 40; i++, t += 30_000) s.applySackDelta("Test Silk", 10, t);
		assertEquals(flintRate, s.ratePerHour(flint), "flint rate is frozen, not diluted");
		assertTrue(s.isPaused(flint, t));
		assertFalse(s.isPaused(silk, t - 30_000));
		assertEquals(1_200, s.ratePerHour(silk), 0.001);
	}

	@Test
	void rateOnlyChangesOnSackMessages() {
		TrackerState.Entry e = s.entry("Test Steady");
		long t = 1_700_000_000_000L;
		for (int i = 0; i <= 4; i++, t += 30_000) s.applySackDelta("Test Steady", 100, t);
		double before = s.ratePerHour(e);
		assertTrue(before > 0);
		long inv = 0;
		for (int i = 0; i < 5; i++) s.setInventoryCount(e, inv += 1, true, t - 25_000 + i * 5_000);
		assertEquals(before, s.ratePerHour(e), "inventory pickups don't move the rate");
		s.applySackDelta("Test Steady", 100, t + 5_000);
		assertNotEquals(before, s.ratePerHour(e));
	}

	@Test
	void itemsNeverInSacksStillGetARate() {
		TrackerState.Entry e = s.entry("Test No Sack");
		long t = 1_700_000_000_000L;
		for (int i = 1; i <= 5; i++) s.setInventoryCount(e, i * 10L, true, t + i * 10_000L);
		assertTrue(s.ratePerHour(e) > 0);
	}

	@Test
	void storagePagesAddToTotalsWithoutGains() {
		s.setSackTotal("Test Stored", 100, 0);
		s.setStoragePage("Test Page 1", java.util.Map.of("Test Stored", 64L));
		s.setStoragePage("Test Page 2", java.util.Map.of("Test Stored", 10L, "Test Other", 5L));
		TrackerState.Entry e = s.find("Test Stored");
		assertEquals(74, e.storageCount);
		assertEquals(174L, e.total());
		assertEquals(0, e.sessionGain);
		s.setStoragePage("Test Page 1", java.util.Map.of());
		assertEquals(110L, e.total());
		s.setCountStorage(false);
		assertEquals(100L, e.total());
		s.setCountStorage(true);
		assertEquals(110L, e.total());
		s.setStoragePage("Test Page 2", java.util.Map.of());
	}

	@Test
	void sessionListsEverythingGainedBiggestFirst() {
		s.startSession();
		assertTrue(s.sessionRunning());
		long t = 1_700_000_000_000L;
		s.applySackDelta("Test Session Small", 5, t);
		s.applySackDelta("Test Session Big", 500, t);
		var top = s.topSessionGains(2);
		assertEquals("Test Session Big", top.get(0).name);
		assertEquals("Test Session Small", top.get(1).name);
		s.stopSession();
		assertFalse(s.sessionRunning());
	}

	@Test
	void unsyncedSackStillTracksGains() {
		assertTrue(s.applySackDelta("Test Unsynced", 50, 0));
		TrackerState.Entry e = s.find("test unsynced");
		assertNull(e.sackTotal);
		assertEquals(50, e.sessionGain);
	}
}
