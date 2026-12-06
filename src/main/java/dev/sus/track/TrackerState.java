package dev.sus.track;

import dev.sus.config.StashConfig;
import dev.sus.util.Names;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public final class TrackerState {
	private static final long MOVE_MATCH_MS = 90_000;

	public static final class Entry {
		public final String name;
		public Long sackTotal;
		public long sackSyncedAt;
		public long invCount;
		public long sessionGain;
		public boolean seenInSack;

		long pendingMoved;
		long pendingMovedUntil;

		Entry(String name) {
			this.name = name;
		}

		public Long total() {
			if (sackTotal == null && invCount == 0) return null;
			return (sackTotal == null ? 0 : sackTotal) + invCount;
		}
	}

	private static final TrackerState INSTANCE = new TrackerState();

	public static TrackerState get() {
		return INSTANCE;
	}

	private final Map<String, Entry> entries = new LinkedHashMap<>();
	private long sessionStart = System.currentTimeMillis();
	private long activeMs;
	private long lastGainAt;
	private boolean totalsDirty;

	private TrackerState() {}

	public void loadTotals(Map<String, Long> saved, Map<String, Long> syncedAt) {
		saved.forEach((name, v) -> {
			if (v == null) return;
			Entry e = entry(name);
			e.sackTotal = v;
			Long at = syncedAt.get(name);
			e.sackSyncedAt = at == null ? 0 : at;
		});
	}

	public Entry entry(String name) {
		String clean = Names.clean(name);
		return entries.computeIfAbsent(Names.key(clean), k -> new Entry(clean));
	}

	public Entry find(String name) {
		return entries.get(Names.key(name));
	}

	public Collection<Entry> all() {
		return Collections.unmodifiableCollection(entries.values());
	}

	public boolean applySackDelta(String name, long amount, long now) {
		Entry e = entry(name);
		e.seenInSack = true;
		if (e.sackTotal != null) {
			e.sackTotal = Math.max(0, e.sackTotal + amount);
			totalsDirty = true;
		}
		if (amount <= 0) return false;

		long gain = amount;
		if (e.pendingMoved > 0 && now <= e.pendingMovedUntil) {
			long matched = Math.min(e.pendingMoved, gain);
			e.pendingMoved -= matched;
			gain -= matched;
		}
		e.sessionGain += gain;
		return gain > 0;
	}

	public void setSackTotal(String name, long total, long now) {
		Entry e = entry(name);
		e.seenInSack = true;
		e.sackSyncedAt = now;
		if (e.sackTotal == null || e.sackTotal != total) {
			e.sackTotal = total;
		}
		totalsDirty = true;
	}

	public void clearSackTotal(String name) {
		Entry e = find(name);
		if (e != null && e.sackTotal != null) {
			e.sackTotal = null;
			e.sackSyncedAt = 0;
			totalsDirty = true;
		}
	}

	public boolean setInventoryCount(Entry e, long count, boolean countGain, long now) {
		long diff = count - e.invCount;
		e.invCount = count;
		if (diff < 0) {
			e.pendingMoved = (now <= e.pendingMovedUntil ? e.pendingMoved : 0) - diff;
			e.pendingMovedUntil = now + MOVE_MATCH_MS;
			return false;
		}
		if (diff > 0 && countGain) {
			e.sessionGain += diff;
			return true;
		}
		return false;
	}

	public void markActivity(long now, int windowSeconds) {
		long idleMs = StashConfig.get().general.idleTimeoutSeconds * 1000L;
		if (lastGainAt > 0 && now - lastGainAt <= idleMs) {
			activeMs += now - lastGainAt;
		} else {
			activeMs += Math.max(1, windowSeconds) * 1000L;
		}
		lastGainAt = now;
	}

	public void resetSession() {
		for (Entry e : entries.values()) e.sessionGain = 0;
		sessionStart = System.currentTimeMillis();
		activeMs = 0;
		lastGainAt = 0;
	}

	public long sessionStart() {
		return sessionStart;
	}

	public long activeMs(long now) {
		long idleMs = StashConfig.get().general.idleTimeoutSeconds * 1000L;
		long live = (lastGainAt > 0 && now - lastGainAt <= idleMs) ? now - lastGainAt : 0;
		return activeMs + live;
	}

	public boolean isIdle(long now) {
		return lastGainAt == 0 || now - lastGainAt > StashConfig.get().general.idleTimeoutSeconds * 1000L;
	}

	public double ratePerHour(Entry e, long now) {
		long ms = activeMs(now);
		if (ms < 5_000 || e.sessionGain <= 0) return 0;
		return e.sessionGain * 3_600_000.0 / ms;
	}

	public boolean flushTotals(StashConfig cfg) {
		if (!totalsDirty) return false;
		Map<String, Long> totals = new LinkedHashMap<>();
		Map<String, Long> synced = new HashMap<>();
		for (Entry e : entries.values()) {
			if (e.sackTotal == null) continue;
			totals.put(e.name, e.sackTotal);
			if (e.sackSyncedAt > 0) synced.put(e.name, e.sackSyncedAt);
		}
		cfg.sackTotals = totals;
		cfg.sackSyncedAt = synced;
		totalsDirty = false;
		return true;
	}
}
