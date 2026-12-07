package dev.sus.track;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

public final class SackPredictor {
	static final long DEFAULT_INTERVAL_MS = 30_000;
	static final long MIN_INTERVAL_MS = 10_000;
	static final long MAX_INTERVAL_MS = 60_000;
	private static final int GAPS = 5;

	private static final SackPredictor INSTANCE = new SackPredictor();

	public static SackPredictor get() {
		return INSTANCE;
	}

	private final Deque<Long> gaps = new ArrayDeque<>();
	private long lastMessageAt;

	public void onMessage(long now) {
		if (lastMessageAt > 0 && now > lastMessageAt) {
			long gap = now - lastMessageAt;
			if (gap <= MAX_INTERVAL_MS * 2) {
				gaps.addLast(gap);
				while (gaps.size() > GAPS) gaps.pollFirst();
			}
		}
		lastMessageAt = Math.max(lastMessageAt, now);
	}

	public long interval() {
		if (gaps.isEmpty()) return DEFAULT_INTERVAL_MS;
		List<Long> sorted = new ArrayList<>(gaps);
		Collections.sort(sorted);
		int n = sorted.size();
		long median = n % 2 == 1 ? sorted.get(n / 2) : (sorted.get(n / 2 - 1) + sorted.get(n / 2)) / 2;
		return Math.max(MIN_INTERVAL_MS, Math.min(MAX_INTERVAL_MS, median));
	}

	public long nextInMs(long now, long idleTimeoutMs) {
		if (lastMessageAt == 0 || now - lastMessageAt > idleTimeoutMs) return -1;
		return Math.max(0, lastMessageAt + interval() - now);
	}

	public long predictedGain(double ratePerHour, boolean paused, long now) {
		if (paused || ratePerHour <= 0 || lastMessageAt == 0 || now <= lastMessageAt) return 0;
		long elapsed = Math.min(now - lastMessageAt, interval());
		return (long) (ratePerHour * elapsed / 3_600_000.0);
	}

	public void clear() {
		gaps.clear();
		lastMessageAt = 0;
	}
}
