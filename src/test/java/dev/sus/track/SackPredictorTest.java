package dev.sus.track;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SackPredictorTest {
	private static final long T0 = 1_700_000_000_000L;
	private static final long IDLE = 180_000;

	@Test
	void defaultsToThirtySeconds() {
		SackPredictor p = new SackPredictor();
		assertEquals(30_000, p.interval());
		assertEquals(-1, p.nextInMs(T0, IDLE));
		p.onMessage(T0);
		assertEquals(30_000, p.interval());
		assertEquals(20_000, p.nextInMs(T0 + 10_000, IDLE));
	}

	@Test
	void usesTheMedianGap() {
		SackPredictor p = new SackPredictor();
		long t = T0;
		p.onMessage(t);
		for (long gap : new long[]{20_000, 21_000, 90_000, 19_000, 20_500}) p.onMessage(t += gap);
		assertEquals(20_500, p.interval());
	}

	@Test
	void intervalIsClamped() {
		SackPredictor fast = new SackPredictor();
		fast.onMessage(T0);
		fast.onMessage(T0 + 2_000);
		assertEquals(SackPredictor.MIN_INTERVAL_MS, fast.interval());
	}

	@Test
	void longBreaksAreNotGaps() {
		SackPredictor p = new SackPredictor();
		p.onMessage(T0);
		p.onMessage(T0 + 10 * 60_000);
		assertEquals(30_000, p.interval());
	}

	@Test
	void predictionGrowsThenStopsAtOneInterval() {
		SackPredictor p = new SackPredictor();
		p.onMessage(T0);
		assertEquals(0, p.predictedGain(3_600, false, T0));
		assertEquals(15, p.predictedGain(3_600, false, T0 + 15_000));
		assertEquals(30, p.predictedGain(3_600, false, T0 + 29_999 + 1));
		assertEquals(30, p.predictedGain(3_600, false, T0 + 50_000));
	}

	@Test
	void pausedOrRatelessItemsPredictNothing() {
		SackPredictor p = new SackPredictor();
		p.onMessage(T0);
		assertEquals(0, p.predictedGain(3_600, true, T0 + 15_000));
		assertEquals(0, p.predictedGain(0, false, T0 + 15_000));
		assertEquals(-1, p.nextInMs(T0 + IDLE + 1, IDLE));
	}
}
