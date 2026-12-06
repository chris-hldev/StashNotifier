package dev.sus.craft;

import dev.sus.config.StashConfig;
import dev.sus.track.TrackerState;

import java.util.ArrayList;
import java.util.List;

public record IngredientProgress(RecipeService.Status status, long wanted, long canCraft, double fraction,
		long etaMs, double coins, List<Row> rows) {

	public record Row(String name, long have, long need, double ratePerHour) {
		public boolean done() {
			return have >= need;
		}
	}

	public static boolean active(StashConfig.Tracked t) {
		if (t.ingredients != null) return t.ingredients;
		TrackerState.Entry e = TrackerState.get().find(t.name);
		if (e != null && (e.sackTotal != null || e.seenInSack)) return false;
		return RecipeService.resolve(t.name).status() == RecipeService.Status.FOUND;
	}

	public static IngredientProgress of(StashConfig.Tracked t, long now) {
		RecipeService.Resolved r = RecipeService.resolve(t.name);
		long wanted = t.goal != null && t.goal > 0 ? t.goal : 1;
		if (r.status() != RecipeService.Status.FOUND) {
			return new IngredientProgress(r.status(), wanted, 0, 0, -1, 0, List.of());
		}
		return compute(r, wanted, now);
	}

	static IngredientProgress compute(RecipeService.Resolved r, long wanted, long now) {
		TrackerState state = TrackerState.get();
		List<Row> rows = new ArrayList<>();
		long canCraft = Long.MAX_VALUE;
		double haveSum = 0, needSum = 0;
		long eta = 0;
		boolean etaKnown = true;

		for (RecipeService.Ingredient in : r.ingredients().values()) {
			TrackerState.Entry e = state.find(in.name());
			Long total = e == null ? null : e.total();
			long have = total == null ? 0 : total;
			long need = (long) Math.ceil(in.perCraft() * wanted);
			double rate = e == null ? 0 : state.ratePerHour(e, now);
			rows.add(new Row(in.name(), have, need, rate));

			canCraft = Math.min(canCraft, (long) Math.floor(have / in.perCraft()));
			haveSum += Math.min(have, need);
			needSum += need;
			if (have < need) {
				if (rate > 0) eta = Math.max(eta, (long) ((need - have) / rate * 3_600_000));
				else etaKnown = false;
			}
		}
		if (rows.isEmpty()) canCraft = 0;
		double fraction = needSum <= 0 ? 1 : haveSum / needSum;
		double coins = r.recipe().coins() / r.recipe().outputCount() * wanted;
		return new IngredientProgress(RecipeService.Status.FOUND, wanted, canCraft, fraction,
			fraction >= 1 ? 0 : etaKnown ? eta : -1, coins, rows);
	}
}
