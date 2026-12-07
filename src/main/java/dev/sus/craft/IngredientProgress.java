package dev.sus.craft;

import dev.sus.config.StashConfig;
import dev.sus.track.TrackerState;
import dev.sus.util.Names;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public record IngredientProgress(RecipeService.Status status, long wanted, long canCraft, double fraction,
		long etaMs, double coins, List<Row> rows, String limiting, List<String> noRate) {

	public static final long ETA_UNKNOWN = -1;

	public record Row(int depth, String name, double have, double need, double fraction, long canCraft,
			double ratePerHour, long etaMs, boolean paused, boolean leaf, double used, double perGoal) {
		public boolean done() {
			return fraction >= 1;
		}
	}

	public record Stock(long total, double ratePerHour, boolean paused) {
		static final Stock NONE = new Stock(0, 0, true);
	}

	public static boolean active(StashConfig.Tracked t) {
		if (t.ingredients != null) return t.ingredients;
		TrackerState.Entry e = TrackerState.get().find(t.name);
		if (e != null && (e.sackTotal != null || e.seenInSack)) return false;
		return RecipeService.resolve(t.name).status() == RecipeService.Status.FOUND;
	}

	public static IngredientProgress of(StashConfig.Tracked t, long now) {
		return of(t, now, false);
	}

	public static IngredientProgress of(StashConfig.Tracked t, long now, boolean predict) {
		long wanted = t.goal != null && t.goal > 0 ? t.goal : 1;
		RecipeTree.Built b = RecipeTree.forItem(t.name);
		if (b.status() != RecipeService.Status.FOUND) return empty(b.status(), wanted);
		TrackerState state = TrackerState.get();
		return compute(b.root(), wanted, name -> {
			TrackerState.Entry e = state.find(name);
			if (e == null) return Stock.NONE;
			Long total = predict ? state.displayTotal(e, now) : e.total();
			return new Stock(total == null ? 0 : total, state.ratePerHour(e), state.isPaused(e, now));
		});
	}

	static IngredientProgress empty(RecipeService.Status status, long wanted) {
		return new IngredientProgress(status, wanted, 0, 0, ETA_UNKNOWN, 0, List.of(), null, List.of());
	}

	static IngredientProgress compute(RecipeTree.Node root, long wanted, Function<String, Stock> stocks) {
		Calc c = new Calc(stocks);
		Result r = c.visit(root, wanted, 1, 0, true);
		double fraction = wanted <= 0 ? 1 : Math.min(1, r.units / wanted);
		long canCraft = (long) Math.floor(r.units + 1e-9);

		String limiting = null;
		double lowest = 1;
		List<Row> rows = merge(c.rows);
		for (Row row : rows) {
			if (row.leaf() && row.fraction() < lowest) {
				lowest = row.fraction();
				limiting = row.name();
			}
		}
		long eta = fraction >= 1 ? 0 : r.etaUnknown ? ETA_UNKNOWN : r.etaMs;
		return new IngredientProgress(RecipeService.Status.FOUND, wanted, canCraft, fraction, eta, r.coins,
			rows, limiting, List.copyOf(c.noRate));
	}

	private static final class Acc {
		final Row first;
		double need, used, perGoal;
		long eta;
		long minCanCraft = Long.MAX_VALUE;
		int count;
		boolean unknown;

		Acc(Row first) {
			this.first = first;
		}

		void add(Row r) {
			need += r.need();
			used += r.used();
			perGoal += r.perGoal();
			count++;
			minCanCraft = Math.min(minCanCraft, r.canCraft());
			if (r.etaMs() == ETA_UNKNOWN) unknown = true;
			else eta = Math.max(eta, r.etaMs());
		}
	}

	static List<Row> merge(List<Row> rows) {
		Map<String, Acc> byName = new LinkedHashMap<>();
		for (Row r : rows) byName.computeIfAbsent(Names.key(r.name()), k -> new Acc(r)).add(r);
		List<Row> out = new ArrayList<>();
		for (Acc a : byName.values()) {
			Row f = a.first;
			double fraction = a.need <= 0 ? 1 : Math.min(1, a.used / a.need);
			long canCraft;
			if (a.count == 1) canCraft = f.canCraft();
			else if (f.leaf()) canCraft = a.perGoal > 0 ? (long) Math.floor(f.have() / a.perGoal + 1e-9) : 0;
			else canCraft = a.minCanCraft;
			long eta;
			if (fraction >= 1) eta = 0;
			else if (f.leaf()) eta = f.ratePerHour() > 0 ? (long) ((a.need - a.used) / f.ratePerHour() * 3_600_000) : ETA_UNKNOWN;
			else eta = a.unknown ? ETA_UNKNOWN : a.eta;
			out.add(new Row(f.depth(), f.name(), f.have(), a.need, fraction, canCraft, f.ratePerHour(), eta,
				f.paused(), f.leaf(), a.used, a.perGoal));
		}
		return List.copyOf(out);
	}

	public static List<Row> combined(List<IngredientProgress> recipes) {
		Map<String, Acc> byName = new LinkedHashMap<>();
		for (IngredientProgress p : recipes) {
			for (Row r : p.rows()) if (r.leaf()) byName.computeIfAbsent(Names.key(r.name()), k -> new Acc(r)).add(r);
		}
		List<Row> out = new ArrayList<>();
		for (Acc a : byName.values()) {
			Row f = a.first;
			double covered = Math.min(f.have(), a.need);
			double fraction = a.need <= 0 ? 1 : covered / a.need;
			long eta = fraction >= 1 ? 0 : f.ratePerHour() > 0
				? (long) ((a.need - covered) / f.ratePerHour() * 3_600_000) : ETA_UNKNOWN;
			out.add(new Row(1, f.name(), f.have(), a.need, fraction, -1, f.ratePerHour(), eta, f.paused(), true, covered, a.perGoal));
		}
		out.sort(java.util.Comparator.comparingDouble(Row::fraction));
		return List.copyOf(out);
	}

	private record Result(double units, long etaMs, boolean etaUnknown, double coins) {}

	private static final class Calc {
		final Function<String, Stock> stocks;
		final Map<String, Double> pool = new HashMap<>();
		final List<Row> rows = new ArrayList<>();
		final Set<String> noRate = new LinkedHashSet<>();

		Calc(Function<String, Stock> stocks) {
			this.stocks = stocks;
		}

		double available(String name) {
			return pool.computeIfAbsent(Names.key(name), k -> (double) stock(name).total());
		}

		Stock stock(String name) {
			Stock s = stocks.apply(name);
			return s == null ? Stock.NONE : s;
		}

		void consume(List<RecipeTree.Tier> tiers, double units) {
			for (RecipeTree.Tier t : tiers) {
				if (units <= 0) return;
				double have = available(t.name()) / t.perTop();
				double take = Math.min(have, units);
				pool.put(Names.key(t.name()), available(t.name()) - take * t.perTop());
				units -= take;
			}
		}

		Result visit(RecipeTree.Node n, double need, double perGoal, int depth, boolean root) {
			double have = 0;
			double owned = 0;
			if (!root) {
				for (RecipeTree.Tier t : n.tiers()) {
					have += available(t.name()) / t.perTop();
					owned += stock(t.name()).total() / t.perTop();
				}
			}
			double used = Math.min(have, need);
			if (!root) consume(n.tiers(), used);
			double remaining = need - used;

			int index = rows.size();
			if (!root) rows.add(null);

			double coins = remaining * n.coinsPerCraft();
			double childUnits = 0;
			long eta = 0;
			boolean unknown = false;
			if (!n.leaf() && remaining > 1e-9) {
				childUnits = Double.MAX_VALUE;
				for (RecipeTree.Node c : n.children()) {
					Result r = visit(c, remaining * c.perParent(), perGoal * c.perParent(), depth + 1, false);
					childUnits = Math.min(childUnits, r.units / c.perParent());
					eta = Math.max(eta, r.etaMs);
					unknown |= r.etaUnknown;
					coins += r.coins;
				}
			}

			double units = have + childUnits;
			double fraction = need <= 0 ? 1 : Math.min(1, units / need);
			double rate = 0;
			boolean paused = true;
			if (n.leaf()) {
				for (RecipeTree.Tier t : n.tiers()) {
					Stock s = stock(t.name());
					if (s.ratePerHour() > 0) {
						rate += s.ratePerHour() / t.perTop();
						paused &= s.paused();
					}
				}
				if (units < need - 1e-9) {
					if (rate > 0) eta = (long) ((need - units) / rate * 3_600_000);
					else {
						unknown = true;
						noRate.add(n.name());
					}
				}
			}
			if (units >= need - 1e-9) {
				eta = 0;
				unknown = false;
			}

			if (!root) {
				long canCraft = perGoal > 0 ? (long) Math.floor(units / perGoal + 1e-9) : 0;
				rows.set(index, new Row(depth, n.name(), owned, need, fraction, canCraft, rate,
					unknown ? ETA_UNKNOWN : eta, paused, n.leaf(), Math.min(units, need), perGoal));
			}
			return new Result(units, eta, unknown, coins);
		}
	}
}
