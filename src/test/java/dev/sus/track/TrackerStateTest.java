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
	void unsyncedSackStillTracksGains() {
		assertTrue(s.applySackDelta("Test Unsynced", 50, 0));
		TrackerState.Entry e = s.find("test unsynced");
		assertNull(e.sackTotal);
		assertEquals(50, e.sessionGain);
	}
}
