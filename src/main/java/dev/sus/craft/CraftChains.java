package dev.sus.craft;

import dev.sus.util.Names;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public final class CraftChains {
	public record Recipe(String output, long count, String input) {}

	private static final String[] GEMS = {
		"Ruby", "Amber", "Sapphire", "Jade", "Amethyst", "Topaz", "Jasper",
		"Opal", "Aquamarine", "Citrine", "Peridot", "Onyx"
	};

	private static final String[][] ENCHANTED = {
		{"Cobblestone", "Enchanted Cobblestone"},
		{"Coal", "Enchanted Coal", "Enchanted Block of Coal"},
		{"Iron Ingot", "Enchanted Iron", "Enchanted Iron Block"},
		{"Gold Ingot", "Enchanted Gold", "Enchanted Gold Block"},
		{"Diamond", "Enchanted Diamond", "Enchanted Diamond Block"},
		{"Emerald", "Enchanted Emerald", "Enchanted Emerald Block"},
		{"Redstone", "Enchanted Redstone", "Enchanted Redstone Block"},
		{"Lapis Lazuli", "Enchanted Lapis Lazuli", "Enchanted Lapis Block"},
		{"Mithril", "Enchanted Mithril", "Refined Mithril"},
		{"Titanium", "Enchanted Titanium", "Refined Titanium"},
		{"Glacite", "Enchanted Glacite"},
		{"Umber", "Enchanted Umber"},
		{"Tungsten", "Enchanted Tungsten"},
		{"Hard Stone", "Enchanted Hard Stone", "Concentrated Stone"},
		{"End Stone", "Enchanted End Stone"},
		{"Obsidian", "Enchanted Obsidian"},
		{"Quartz", "Enchanted Quartz", "Enchanted Quartz Block"},
		{"Glowstone Dust", "Enchanted Glowstone Dust", "Enchanted Glowstone"},
		{"Ice", "Packed Ice", "Enchanted Ice", "Enchanted Packed Ice"},
		{"Sand", "Enchanted Sand"},
		{"Gravel", "Enchanted Flint"},
		{"Netherrack", "Enchanted Netherrack"},
		{"Wheat", "Enchanted Bread"},
		{"Carrot", "Enchanted Carrot", "Enchanted Golden Carrot"},
		{"Potato", "Enchanted Potato", "Enchanted Baked Potato"},
		{"Sugar Cane", "Enchanted Sugar", "Enchanted Sugar Cane"},
		{"Pumpkin", "Enchanted Pumpkin", "Polished Pumpkin"},
		{"Melon", "Enchanted Melon", "Enchanted Melon Block"},
		{"Cactus", "Enchanted Cactus Green", "Enchanted Cactus"},
		{"Cocoa Beans", "Enchanted Cocoa Beans", "Enchanted Cookie"},
		{"Nether Wart", "Enchanted Nether Wart", "Mutant Nether Wart"},
		{"Red Mushroom", "Enchanted Red Mushroom", "Enchanted Red Mushroom Block"},
		{"Brown Mushroom", "Enchanted Brown Mushroom", "Enchanted Brown Mushroom Block"},
		{"Rotten Flesh", "Enchanted Rotten Flesh"},
		{"Bone", "Enchanted Bone", "Enchanted Bone Block"},
		{"String", "Enchanted String"},
		{"Spider Eye", "Enchanted Spider Eye", "Enchanted Fermented Spider Eye"},
		{"Gunpowder", "Enchanted Gunpowder", "Enchanted Firework Rocket"},
		{"Ender Pearl", "Enchanted Ender Pearl", "Enchanted Eye of Ender"},
		{"Slimeball", "Enchanted Slimeball", "Enchanted Slime Block"},
		{"Blaze Rod", "Enchanted Blaze Powder", "Enchanted Blaze Rod"},
		{"Magma Cream", "Enchanted Magma Cream"},
		{"Ghast Tear", "Enchanted Ghast Tear"},
		{"Raw Fish", "Enchanted Raw Fish", "Enchanted Cooked Fish"},
		{"Raw Salmon", "Enchanted Raw Salmon", "Enchanted Cooked Salmon"},
		{"Prismarine Shard", "Enchanted Prismarine Shard"},
		{"Prismarine Crystals", "Enchanted Prismarine Crystals"},
		{"Clay Ball", "Enchanted Clay Ball"},
		{"Lily Pad", "Enchanted Lily Pad"},
		{"Ink Sack", "Enchanted Ink Sack"},
		{"Sponge", "Enchanted Sponge", "Enchanted Wet Sponge"},
		{"Oak Wood", "Enchanted Oak Wood"},
		{"Spruce Wood", "Enchanted Spruce Wood"},
		{"Birch Wood", "Enchanted Birch Wood"},
		{"Dark Oak Wood", "Enchanted Dark Oak Wood"},
		{"Acacia Wood", "Enchanted Acacia Wood"},
		{"Jungle Wood", "Enchanted Jungle Wood"},
	};

	private static final Map<String, Long> EXTRA = Map.ofEntries(
		Map.entry("Enchanted Cobblestone", 160L),
		Map.entry("Enchanted Lapis Lazuli", 160L),
		Map.entry("Enchanted Bread", 60L),
		Map.entry("Enchanted Cookie", 128L),
		Map.entry("Enchanted Firework Rocket", 64L),
		Map.entry("Enchanted Eye of Ender", 16L),
		Map.entry("Enchanted Blaze Powder", 160L),
		Map.entry("Enchanted Blaze Rod", 160L),
		Map.entry("Packed Ice", 9L),
		Map.entry("Enchanted Ice", 160L),
		Map.entry("Enchanted Packed Ice", 160L),
		Map.entry("Enchanted Ink Sack", 80L),
		Map.entry("Enchanted Sponge", 40L),
		Map.entry("Enchanted Wet Sponge", 40L),
		Map.entry("Enchanted Prismarine Shard", 80L),
		Map.entry("Enchanted Prismarine Crystals", 80L),
		Map.entry("Enchanted Golden Carrot", 128L),
		Map.entry("Enchanted Baked Potato", 160L),
		Map.entry("Polished Pumpkin", 160L),
		Map.entry("Enchanted Melon Block", 160L),
		Map.entry("Enchanted Cactus", 160L),
		Map.entry("Mutant Nether Wart", 160L),
		Map.entry("Enchanted Red Mushroom Block", 64L),
		Map.entry("Enchanted Brown Mushroom Block", 64L),
		Map.entry("Enchanted Bone Block", 160L),
		Map.entry("Enchanted Fermented Spider Eye", 64L),
		Map.entry("Enchanted Slime Block", 160L),
		Map.entry("Enchanted Cooked Fish", 160L),
		Map.entry("Enchanted Cooked Salmon", 160L),
		Map.entry("Enchanted Glowstone", 160L),
		Map.entry("Concentrated Stone", 576L)
	);

	private final Map<String, Recipe> builtIn = new LinkedHashMap<>();
	private final Map<String, Recipe> custom = new LinkedHashMap<>();

	public CraftChains() {
		for (String gem : GEMS) {
			addBuiltIn("Flawed " + gem + " Gemstone", 80, "Rough " + gem + " Gemstone");
			addBuiltIn("Fine " + gem + " Gemstone", 80, "Flawed " + gem + " Gemstone");
			addBuiltIn("Flawless " + gem + " Gemstone", 80, "Fine " + gem + " Gemstone");
			addBuiltIn("Perfect " + gem + " Gemstone", 5, "Flawless " + gem + " Gemstone");
		}
		for (String[] chain : ENCHANTED) {
			for (int i = 1; i < chain.length; i++) {
				addBuiltIn(chain[i], EXTRA.getOrDefault(chain[i], 160L), chain[i - 1]);
			}
		}
	}

	private void addBuiltIn(String output, long count, String input) {
		builtIn.put(Names.key(output), new Recipe(Names.clean(output), count, Names.clean(input)));
	}

	public void setCustom(Collection<Recipe> recipes) {
		custom.clear();
		for (Recipe r : recipes) custom.put(Names.key(r.output()), r);
	}

	public Recipe recipeFor(String output) {
		String k = Names.key(output);
		Recipe r = custom.get(k);
		return r != null ? r : builtIn.get(k);
	}

	public long baseCost(String target, String base) {
		String baseKey = Names.key(base);
		String cur = target;
		long total = 1;
		for (int depth = 0; depth < 16; depth++) {
			if (Names.key(cur).equals(baseKey)) return depth == 0 ? -1 : total;
			Recipe r = recipeFor(cur);
			if (r == null) return -1;
			total = Math.multiplyExact(total, r.count());
			cur = r.input();
		}
		return -1;
	}

	public Iterable<String> outputs() {
		Map<String, String> all = new HashMap<>();
		builtIn.values().forEach(r -> all.put(Names.key(r.output()), r.output()));
		custom.values().forEach(r -> all.put(Names.key(r.output()), r.output()));
		return all.values();
	}
}
