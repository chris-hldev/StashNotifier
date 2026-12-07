package dev.sus.track;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public final class ItemRate {
	public static final long WINDOW_MS = 5 * 60_000L;
	static final long MIN_SPAN_MS = 15_000L;

	private record Gain(long activeAt, long amount) {}

	public static final class Saved {
		public long activeClock;
		public long lastGainAt;
		public double shown = -1;
		public List<long[]> gains = new ArrayList<>();
	}

	private final Deque<Gain> gains = new ArrayDeque<>();
	private long activeClock;
	private long lastGainAt;
	private double shown;

	public void add(long amount, long now, long timeoutMs) {
		if (amount <= 0) return;
		boolean running = lastGainAt > 0 && now >= lastGainAt && now - lastGainAt <= timeoutMs;
		if (running) {
			activeClock += now - lastGainAt;
			gains.addLast(new Gain(activeClock, amount));
		}
		lastGainAt = Math.max(lastGainAt, now);
		trim();
	}

	public void retract(long amount) {
		while (amount > 0 && !gains.isEmpty()) {
			Gain last = gains.pollLast();
			long keep = last.amount() - amount;
			amount -= last.amount();
			if (keep > 0) gains.addLast(new Gain(last.activeAt(), keep));
		}
	}

	public double perHour() {
		long span = Math.min(WINDOW_MS, activeClock);
		if (span < MIN_SPAN_MS) return 0;
		long from = activeClock - span;
		long sum = 0;
		for (Gain g : gains) if (g.activeAt() > from) sum += g.amount();
		return sum * 3_600_000.0 / span;
	}

	public void refresh() {
		shown = perHour();
	}

	public double shownPerHour() {
		return shown;
	}

	public boolean paused(long now, long timeoutMs) {
		return lastGainAt == 0 || now - lastGainAt > timeoutMs;
	}

	public boolean hasRate() {
		return activeClock >= MIN_SPAN_MS;
	}

	public void clear() {
		gains.clear();
		activeClock = 0;
		lastGainAt = 0;
		shown = 0;
	}

	private void trim() {
		long from = activeClock - WINDOW_MS;
		while (!gains.isEmpty() && gains.peekFirst().activeAt() <= from) gains.pollFirst();
	}

	public Saved save() {
		Saved s = new Saved();
		s.activeClock = activeClock;
		s.lastGainAt = lastGainAt;
		s.shown = shown;
		for (Gain g : gains) s.gains.add(new long[]{g.activeAt(), g.amount()});
		return s;
	}

	public void load(Saved s) {
		clear();
		if (s == null) return;
		activeClock = Math.max(0, s.activeClock);
		lastGainAt = Math.max(0, s.lastGainAt);
		if (s.gains != null) {
			for (long[] g : s.gains) {
				if (g != null && g.length == 2 && g[1] > 0) gains.addLast(new Gain(g[0], g[1]));
			}
		}
		trim();
		shown = s.shown >= 0 ? s.shown : perHour();
	}
}
