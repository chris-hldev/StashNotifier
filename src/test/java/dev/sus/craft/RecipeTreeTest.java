package dev.sus.craft;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class RecipeTreeTest {
	private final Map<String, RecipeService.ItemInfo> items = new HashMap<>();

	private void item(String id, String name, boolean vanilla, String type, int count, Object... inputs) {
		NeuRecipe recipe = null;
		if (inputs.length > 0) {
			Map<String, Double> in = new LinkedHashMap<>();
			for (int i = 0; i < inputs.length; i += 2) in.put((String) inputs[i], ((Number) inputs[i + 1]).doubleValue());
			recipe = new NeuRecipe(type, count, in, 0);
		}
		items.put(id, new RecipeService.ItemInfo(id, name, recipe, vanilla));
	}

	private Optional<RecipeService.ItemInfo> source(String id) {
		return Optional.ofNullable(items.get(id));
	}

	private void terminatorData() {
		item("TERMINATOR", "Terminator", false, "crafting", 1, "TARANTULA_SILK", 128, "JUDGEMENT_CORE", 1, "NULL_BLADE", 3);
		item("TARANTULA_SILK", "Tarantula Silk", false, "crafting", 1, "TARANTULA_WEB", 128, "ENCHANTED_FLINT", 32);
		item("ENCHANTED_FLINT", "Enchanted Flint", false, "crafting", 1, "FLINT", 160);
		item("FLINT", "Flint", true, "crafting", 1);
		item("TARANTULA_WEB", "Tarantula Web", false, "crafting", 1);
		item("JUDGEMENT_CORE", "Judgement Core", false, "crafting", 1);
		item("NULL_BLADE", "Null Blade", false, "crafting", 1, "ENCHANTED_QUARTZ_BLOCK", 64, "NULL_EDGE", 3);
		item("ENCHANTED_QUARTZ_BLOCK", "Enchanted Quartz Block", false, "crafting", 1, "ENCHANTED_QUARTZ", 160);
		item("ENCHANTED_QUARTZ", "Enchanted Quartz", false, "crafting", 1, "QUARTZ", 160);
		item("QUARTZ", "Nether Quartz", true, "crafting", 1);
		item("NULL_EDGE", "Null Edge", false, "crafting", 1);
	}

	@Test
	void expandsIntoLayersAndStopsAtEnchantedForms() {
		terminatorData();
		RecipeTree.Built b = RecipeTree.build("TERMINATOR", this::source);
		assertEquals(RecipeService.Status.FOUND, b.status());
		RecipeTree.Node root = b.root();
		assertEquals(List.of("Tarantula Silk", "Judgement Core", "Null Blade"),
			root.children().stream().map(RecipeTree.Node::name).toList());

		RecipeTree.Node silk = root.children().get(0);
		assertEquals(128, silk.perParent());
		assertEquals(List.of("Tarantula Web", "Enchanted Flint"), silk.children().stream().map(RecipeTree.Node::name).toList());

		RecipeTree.Node flint = silk.children().get(1);
		assertTrue(flint.leaf(), "enchanted forms are not broken down into rows");
		assertEquals(List.of(new RecipeTree.Tier("Enchanted Flint", 1), new RecipeTree.Tier("Flint", 160)), flint.tiers());

		RecipeTree.Node quartz = root.children().get(2).children().get(0);
		assertEquals("Enchanted Quartz Block", quartz.name());
		assertTrue(quartz.leaf());
		assertEquals(25_600, quartz.tiers().get(2).perTop(), 1e-9);

		assertTrue(root.children().get(1).leaf(), "mob drops are leaves");
	}

	@Test
	void vanillaItemsAreNotExpanded() {
		item("MINION", "Acacia Minion I", false, "crafting", 1, "LOG_2", 80, "WOOD_AXE", 1);
		item("LOG_2", "Acacia Log", true, "crafting", 1);
		item("WOOD_AXE", "Wooden Axe", true, "crafting", 1, "WOOD", 3, "STICK", 2);
		RecipeTree.Node root = RecipeTree.build("MINION", this::source).root();
		assertTrue(root.children().get(1).leaf());
	}

	@Test
	void reportsLoadingWhileRecipesDownload() {
		terminatorData();
		items.remove("ENCHANTED_FLINT");
		RecipeTree.Built b = RecipeTree.build("TERMINATOR", id -> id.equals("ENCHANTED_FLINT") ? null : source(id));
		assertEquals(RecipeService.Status.LOADING, b.status());
	}

	@Test
	void itemsWithoutARecipe() {
		item("JUDGEMENT_CORE", "Judgement Core", false, "crafting", 1);
		assertEquals(RecipeService.Status.NONE, RecipeTree.build("JUDGEMENT_CORE", this::source).status());
		assertEquals(RecipeService.Status.UNKNOWN_ITEM, RecipeTree.build("NOPE", this::source).status());
	}
}
