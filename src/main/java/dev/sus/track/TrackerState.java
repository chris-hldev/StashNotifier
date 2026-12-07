package dev.sus.track;

import dev.sus.config.StashConfig;
import dev.sus.util.Names;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Comparator;
import java.util.Map;

public final class TrackerState {
	private static final long MOVE_MATCH_MS = 90_000;

	public static final class Entry {
		public final String name;
		public Long sackTotal;
		public long sackSyncedAt;
		public long invCount;
		public long storageCount;
		public long sessionGain;
		public boolean seenInSack;
		public final ItemRate rate = new ItemRate();

		long pendingMoved;
		long pendingMovedUntil;
		long pendingWithdrawn;
		long pendingWithdrawnUntil;
		long recentInvGain;
		long recentInvGainUntil;

		Entry(String name) {
			this.name = name;
		}

		public Long total() {
			if (sackTotal == null && invCount == 0 && storageCount == 0) return null;
			return (sackTotal == null ? 0 : sackTotal) + invCount + storageCount;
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
	private long idleTimeoutMs = 180_000;
	private boolean totalsDirty;
	private boolean sessionRunning;
	private final Map<String, Map<String, Long>> storagePages = new LinkedHashMap<>();
	private boolean countStorage = true;

	private TrackerState() {}

	public void setIdleTimeoutMs(long ms) {
		idleTimeoutMs = Math.max(10_000, ms);
	}

	public void setCountStorage(boolean on) {
		if (countStorage == on) return;
		countStorage = on;
		recomputeStorage();
	}

	public void loadStorage(Map<String, Map<String, Long>> saved) {
		storagePages.clear();
		if (saved != null) {
			saved.forEach((page, items) -> {
				if (page != null && items != null) storagePages.put(page, new LinkedHashMap<>(items));
			});
		}
		recomputeStorage();
	}

	public void setStoragePage(String page, Map<String, Long> items) {
		Map<String, Long> clean = new LinkedHashMap<>();
		items.forEach((name, n) -> {
			if (name != null && n != null && n > 0) clean.merge(Names.clean(name), n, Long::sum);
		});
		if (clean.equals(storagePages.get(page))) return;
		storagePages.put(page, clean);
		recomputeStorage();
		totalsDirty = true;
	}

	private void recomputeStorage() {
		for (Entry e : entries.values()) e.storageCount = 0;
		if (!countStorage) return;
		for (Map<String, Long> page : storagePages.values()) {
			page.forEach((name, n) -> entry(name).storageCount += n);
		}
	}

	public long idleTimeoutMs() {
		return idleTimeoutMs;
	}

	public void loadTotals(Map<String, Long> saved, Map<String, Long> syncedAt) {
		saved.forEach((name, v) -> {
			if (v == null) return;
			Entry e = entry(name);
			e.sackTotal = v;
			Long at = syncedAt.get(name);
			e.sackSyncedAt = at == null ? 0 : at;
		});
	}

	public void loadRates(Map<String, ItemRate.Saved> saved) {
		if (saved == null) return;
		saved.forEach((name, s) -> {
			if (name != null && s != null) entry(name).rate.load(s);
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
		if (amount < 0) {
			withdrawn(e, -amount, now);
			e.rate.refresh();
			return false;
		}
		if (amount == 0) return false;

		long gain = amount;
		if (e.pendingMoved > 0 && now <= e.pendingMovedUntil) {
			long matched = Math.min(e.pendingMoved, gain);
			e.pendingMoved -= matched;
			gain -= matched;
		}
		addGain(e, gain, now);
		e.rate.refresh();
		return gain > 0;
	}

	private void withdrawn(Entry e, long amount, long now) {
		if (e.recentInvGain > 0 && now <= e.recentInvGainUntil) {
			long undo = Math.min(e.recentInvGain, amount);
			e.recentInvGain -= undo;
			e.sessionGain = Math.max(0, e.sessionGain - undo);
			e.rate.retract(undo);
			amount -= undo;
		}
		if (amount > 0) {
			e.pendingWithdrawn = (now <= e.pendingWithdrawnUntil ? e.pendingWithdrawn : 0) + amount;
			e.pendingWithdrawnUntil = now + MOVE_MATCH_MS;
		}
	}

	private void addGain(Entry e, long gain, long now) {
		if (gain <= 0) return;
		e.sessionGain += gain;
		e.rate.add(gain, now, idleTimeoutMs);
		totalsDirty = true;
	}

	public void setSackTotal(String name, long total, long now) {
		Entry e = entry(name);
		e.seenInSack = true;
		e.sackSyncedAt = now;
		e.sackTotal = total;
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
		if (diff == 0 || !countGain) return false;
		if (e.pendingWithdrawn > 0 && now <= e.pendingWithdrawnUntil) {
			long matched = Math.min(e.pendingWithdrawn, diff);
			e.pendingWithdrawn -= matched;
			diff -= matched;
		}
		if (diff <= 0) return false;
		e.recentInvGain = (now <= e.recentInvGainUntil ? e.recentInvGain : 0) + diff;
		e.recentInvGainUntil = now + MOVE_MATCH_MS;
		addGain(e, diff, now);
		if (!e.seenInSack) e.rate.refresh();
		return true;
	}

	public void markActivity(long now, int windowSeconds) {
		if (lastGainAt > 0 && now - lastGainAt <= idleTimeoutMs) {
			activeMs += now - lastGainAt;
		} else {
			activeMs += Math.max(1, windowSeconds) * 1000L;
		}
		lastGainAt = now;
	}

	public void resetSession() {
		for (Entry e : entries.values()) {
			e.sessionGain = 0;
			e.rate.clear();
		}
		sessionStart = System.currentTimeMillis();
		activeMs = 0;
		lastGainAt = 0;
		totalsDirty = true;
	}

	public boolean sessionRunning() {
		return sessionRunning;
	}

	public void startSession() {
		resetSession();
		sessionRunning = true;
	}

	public void stopSession() {
		sessionRunning = false;
	}

	public List<Entry> topSessionGains(int limit) {
		List<Entry> out = new ArrayList<>();
		for (Entry e : entries.values()) if (e.sessionGain > 0) out.add(e);
		out.sort(Comparator.comparingLong((Entry e) -> e.sessionGain).reversed());
		return out.size() > limit ? out.subList(0, limit) : out;
	}

	public long sessionStart() {
		return sessionStart;
	}

	public long activeMs(long now) {
		long live = (lastGainAt > 0 && now - lastGainAt <= idleTimeoutMs) ? now - lastGainAt : 0;
		return activeMs + live;
	}

	public boolean isIdle(long now) {
		return lastGainAt == 0 || now - lastGainAt > idleTimeoutMs;
	}

	public double ratePerHour(Entry e) {
		return e == null ? 0 : e.rate.shownPerHour();
	}

	public boolean isPaused(Entry e, long now) {
		return e == null || e.rate.paused(now, idleTimeoutMs);
	}

	public long predicted(Entry e, long now) {
		if (e == null || !e.seenInSack) return 0;
		return SackPredictor.get().predictedGain(ratePerHour(e), isPaused(e, now), now);
	}

	public Long displayTotal(Entry e, long now) {
		Long total = e == null ? null : e.total();
		return total == null ? null : total + predicted(e, now);
	}

	public long nextSackMessageInMs(long now) {
		return SackPredictor.get().nextInMs(now, idleTimeoutMs);
	}

	public boolean flushTotals(StashConfig cfg) {
		if (!totalsDirty) return false;
		Map<String, Long> totals = new LinkedHashMap<>();
		Map<String, Long> synced = new HashMap<>();
		Map<String, ItemRate.Saved> rates = new LinkedHashMap<>();
		for (Entry e : entries.values()) {
			if (e.rate.hasRate()) rates.put(e.name, e.rate.save());
			if (e.sackTotal == null) continue;
			totals.put(e.name, e.sackTotal);
			if (e.sackSyncedAt > 0) synced.put(e.name, e.sackSyncedAt);
		}
		cfg.sackTotals = totals;
		cfg.sackSyncedAt = synced;
		cfg.rates = rates;
		Map<String, Map<String, Long>> pages = new LinkedHashMap<>();
		storagePages.forEach((page, items) -> pages.put(page, new LinkedHashMap<>(items)));
		cfg.storagePages = pages;
		totalsDirty = false;
		return true;
	}
}
