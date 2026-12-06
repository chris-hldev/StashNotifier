package dev.sus.craft;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class IngredientProgressTest {
	private static RecipeTree.Node leaf(String name, double per, RecipeTree.Tier... lower) {
		List<RecipeTree.Tier> tiers = new java.util.ArrayList<>();
		tiers.add(new RecipeTree.Tier(name, 1));
		tiers.addAll(List.of(lower));
		return new RecipeTree.Node(name, name, per, 0, tiers, List.of());
	}

	private static RecipeTree.Node craft(String name, double per, RecipeTree.Node... kids) {
		return new RecipeTree.Node(name, name, per, 0, List.of(new RecipeTree.Tier(name, 1)), List.of(kids));
	}

	private static RecipeTree.Node silk() {
		return craft("Tarantula Silk", 1,
			leaf("Tarantula Web", 128),
			leaf("Enchanted Flint", 32, new RecipeTree.Tier("Flint", 160)));
	}

	private final Map<String, IngredientProgress.Stock> stock = new HashMap<>();

	private void have(String name, long total, double rate) {
		stock.put(name, new IngredientProgress.Stock(total, rate, false));
	}

	private IngredientProgress run(RecipeTree.Node root, long wanted) {
		return IngredientProgress.compute(root, wanted, stock::get);
	}

	@Test
	void limitingIngredientSetsProgressNotTheSumOfEverything() {
		have("Tarantula Web", 128, 0);
		IngredientProgress p = run(silk(), 1);
		assertEquals(0, p.canCraft());
		assertEquals(0, p.fraction(), 1e-9, "the old maths said 80% here");
		assertEquals("Enchanted Flint", p.limiting());
		assertEquals(1, p.rows().get(0).fraction(), 1e-9);
		assertEquals(1, p.rows().get(0).canCraft());
	}

	@Test
	void rawFlintCountsTowardEnchantedFlint() {
		have("Tarantula Web", 64, 0);
		have("Flint", 3_000, 0);
		IngredientProgress p = run(silk(), 1);
		IngredientProgress.Row flint = p.rows().get(1);
		assertEquals(18.75, flint.have(), 1e-9);
		assertEquals(18.75 / 32, flint.fraction(), 1e-9);
		assertEquals(0.5, p.fraction(), 1e-9);
		assertEquals("Tarantula Web", p.limiting());
	}

	@Test
	void extraOfOneIngredientDoesNotHideTheOther() {
		have("Tarantula Web", 10_000, 0);
		have("Enchanted Flint", 64, 0);
		IngredientProgress p = run(silk(), 5);
		assertEquals(2, p.canCraft());
		assertEquals(0.4, p.fraction(), 1e-9);
		assertEquals(78, p.rows().get(0).canCraft());
	}

	@Test
	void etaUsesTheSlowestMissingIngredient() {
		have("Tarantula Web", 64, 64);
		have("Flint", 3_000, 1_600);
		IngredientProgress p = run(silk(), 1);
		assertEquals(3_600_000, p.rows().get(0).etaMs());
		assertEquals((long) ((32 - 18.75) / 10.0 * 3_600_000), p.rows().get(1).etaMs());
		assertEquals(p.rows().get(1).etaMs(), p.etaMs());
	}

	@Test
	void etaIsUnknownAndExplainedWhenSomethingHasNoRate() {
		have("Tarantula Web", 64, 0);
		have("Flint", 3_000, 1_600);
		IngredientProgress p = run(silk(), 1);
		assertEquals(IngredientProgress.ETA_UNKNOWN, p.etaMs());
		assertEquals(List.of("Tarantula Web"), p.noRate());
		assertTrue(p.rows().get(1).etaMs() > 0, "rows that do have a rate still show their own ETA");
	}

	@Test
	void ownedIntermediatesReduceWhatIsNeededBelowThem() {
		RecipeTree.Node bow = craft("Bow", 1, craft("Tarantula Silk", 2,
			leaf("Tarantula Web", 128),
			leaf("Enchanted Flint", 32, new RecipeTree.Tier("Flint", 160))), leaf("Core", 1));
		have("Tarantula Silk", 1, 0);
		have("Core", 1, 0);
		IngredientProgress p = run(bow, 1);
		IngredientProgress.Row web = p.rows().get(1);
		assertEquals(128, web.need(), 1e-9);
		assertEquals(0.5, p.rows().get(0).fraction(), 1e-9);
		assertEquals(0.5, p.fraction(), 1e-9);
	}

	@Test
	void sharedItemsAreNotCountedTwice() {
		RecipeTree.Node root = craft("Thing", 1,
			craft("Left", 1, leaf("Enchanted Flint", 10), leaf("A", 1)),
			craft("Right", 1, leaf("Enchanted Flint", 10), leaf("B", 1)));
		have("Enchanted Flint", 15, 0);
		have("A", 1, 0);
		have("B", 1, 0);
		IngredientProgress p = run(root, 1);
		assertEquals(0.5, p.fraction(), 1e-9);
		assertEquals(0, p.canCraft());
	}

	@Test
	void sameLeafInTwoBranchesBecomesOneRow() {
		RecipeTree.Node root = craft("Thing", 1,
			craft("Left", 1, leaf("Enchanted Mithril", 10), leaf("A", 1)),
			craft("Right", 1, leaf("Enchanted Mithril", 20), leaf("B", 1)));
		have("Enchanted Mithril", 15, 0);
		IngredientProgress p = run(root, 1);
		List<IngredientProgress.Row> mithril = p.rows().stream().filter(r -> r.name().equals("Enchanted Mithril")).toList();
		assertEquals(1, mithril.size());
		assertEquals(30, mithril.get(0).need(), 1e-9);
		assertEquals(15, mithril.get(0).have(), 1e-9);
		assertEquals(0.5, mithril.get(0).fraction(), 1e-9);
		assertEquals(0, mithril.get(0).canCraft());
		assertEquals(2, mithril.get(0).depth());
	}

	@Test
	void duplicateCraftedPartsMergeWithTheirChildren() {
		RecipeTree.Node blade = craft("Null Blade", 1, leaf("Null Edge", 2));
		RecipeTree.Node root = craft("Thing", 1,
			craft("Left", 1, blade, leaf("A", 1)),
			craft("Right", 1, craft("Null Blade", 2, leaf("Null Edge", 2)), leaf("B", 1)));
		have("Null Edge", 3, 0);
		IngredientProgress p = run(root, 1);
		assertEquals(1, p.rows().stream().filter(r -> r.name().equals("Null Blade")).count());
		IngredientProgress.Row edge = p.rows().stream().filter(r -> r.name().equals("Null Edge")).findFirst().orElseThrow();
		assertEquals(6, edge.need(), 1e-9);
		assertEquals(0.5, edge.fraction(), 1e-9);
	}

	@Test
	void combinedMaterialsAddUpAcrossRecipes() {
		have("Acacia Log", 100, 0);
		IngredientProgress a = run(craft("Acacia Minion I", 1, leaf("Acacia Log", 80), leaf("Wooden Axe", 1)), 1);
		IngredientProgress b = run(craft("Acacia Minion II", 1, leaf("Acacia Log", 80), leaf("Acacia Minion I", 1)), 1);
		List<IngredientProgress.Row> all = IngredientProgress.combined(List.of(a, b));
		IngredientProgress.Row logs = all.stream().filter(r -> r.name().equals("Acacia Log")).findFirst().orElseThrow();
		assertEquals(160, logs.need(), 1e-9);
		assertEquals(100, logs.have(), 1e-9);
		assertEquals(100.0 / 160, logs.fraction(), 1e-9);
		assertEquals(0, all.get(0).fraction(), 1e-9, "the most limiting materials come first");
	}

	@Test
	void finishedGoal() {
		have("Tarantula Web", 128, 0);
		have("Enchanted Flint", 32, 0);
		IngredientProgress p = run(silk(), 1);
		assertEquals(1, p.canCraft());
		assertEquals(1, p.fraction(), 1e-9);
		assertEquals(0, p.etaMs());
		assertNull(p.limiting());
	}
}
