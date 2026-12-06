package dev.sus.craft;

import dev.sus.util.Names;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public final class CraftChains {
	public record Recipe(String output, long count, String input) {}

	private static final String[] GEMS = {
		"Ruby", "Amber", "Sapphire", "Jade", "Amethyst", "Topaz", "Jasper",
		"Opal", "Aquamarine", "Citrine", "Peridot", "Onyx"
	};

	private static final String[] CANDIDATES = {
		"Enchanted Cobblestone", "Enchanted Coal", "Enchanted Block of Coal",
		"Enchanted Iron", "Enchanted Iron Block", "Enchanted Gold", "Enchanted Gold Block",
		"Enchanted Diamond", "Enchanted Diamond Block", "Enchanted Emerald", "Enchanted Emerald Block",
		"Enchanted Redstone", "Enchanted Redstone Block", "Enchanted Lapis Lazuli", "Enchanted Lapis Block",
		"Enchanted Mithril", "Refined Mithril", "Enchanted Titanium", "Refined Titanium",
		"Enchanted Glacite", "Enchanted Umber", "Enchanted Tungsten",
		"Enchanted Hard Stone", "Concentrated Stone", "Enchanted End Stone", "Enchanted Obsidian",
		"Enchanted Quartz", "Enchanted Quartz Block", "Enchanted Glowstone Dust", "Enchanted Glowstone",
		"Packed Ice", "Enchanted Ice", "Enchanted Packed Ice", "Enchanted Sand", "Enchanted Flint",
		"Enchanted Netherrack", "Enchanted Bread", "Enchanted Carrot", "Enchanted Golden Carrot",
		"Enchanted Potato", "Enchanted Baked Potato", "Enchanted Sugar", "Enchanted Sugar Cane",
		"Enchanted Pumpkin", "Polished Pumpkin", "Enchanted Melon", "Enchanted Melon Block",
		"Enchanted Cactus Green", "Enchanted Cactus", "Enchanted Cocoa Beans", "Enchanted Cookie",
		"Enchanted Nether Wart", "Mutant Nether Wart", "Enchanted Red Mushroom", "Enchanted Red Mushroom Block",
		"Enchanted Brown Mushroom", "Enchanted Brown Mushroom Block", "Enchanted Rotten Flesh",
		"Enchanted Bone", "Enchanted Bone Block", "Enchanted String", "Enchanted Spider Eye",
		"Enchanted Fermented Spider Eye", "Enchanted Gunpowder", "Enchanted Firework Rocket",
		"Enchanted Ender Pearl", "Enchanted Eye of Ender", "Absolute Ender Pearl",
		"Enchanted Slimeball", "Enchanted Slime Block", "Enchanted Blaze Powder", "Enchanted Blaze Rod",
		"Enchanted Magma Cream", "Enchanted Ghast Tear", "Enchanted Raw Fish", "Enchanted Cooked Fish",
		"Enchanted Raw Salmon", "Enchanted Cooked Salmon", "Enchanted Prismarine Shard",
		"Enchanted Prismarine Crystals", "Enchanted Clay Ball", "Enchanted Lily Pad", "Enchanted Ink Sack",
		"Enchanted Sponge", "Enchanted Wet Sponge", "Enchanted Oak Wood", "Enchanted Spruce Wood",
		"Enchanted Birch Wood", "Enchanted Dark Oak Wood", "Enchanted Acacia Wood", "Enchanted Jungle Wood",
	};

	private static final Set<String> COMMON_WORDS = Set.of(
		"enchanted", "block", "of", "rough", "flawed", "fine", "flawless", "perfect", "gemstone",
		"refined", "packed", "polished", "raw", "cooked", "absolute", "concentrated", "mutant");

	private final Map<String, Recipe> builtIn = new LinkedHashMap<>();
	private final Map<String, Recipe> custom = new LinkedHashMap<>();
	private Function<String, Recipe> lookup = name -> null;

	public CraftChains() {
		for (String gem : GEMS) {
			addBuiltIn("Flawed " + gem + " Gemstone", 80, "Rough " + gem + " Gemstone");
			addBuiltIn("Fine " + gem + " Gemstone", 80, "Flawed " + gem + " Gemstone");
			addBuiltIn("Flawless " + gem + " Gemstone", 80, "Fine " + gem + " Gemstone");
			addBuiltIn("Perfect " + gem + " Gemstone", 5, "Flawless " + gem + " Gemstone");
		}
	}

	private void addBuiltIn(String output, long count, String input) {
		builtIn.put(Names.key(output), new Recipe(Names.clean(output), count, Names.clean(input)));
	}

	public void setLookup(Function<String, Recipe> lookup) {
		this.lookup = lookup == null ? name -> null : lookup;
	}

	public void setCustom(Collection<Recipe> recipes) {
		custom.clear();
		for (Recipe r : recipes) custom.put(Names.key(r.output()), r);
	}

	public Recipe recipeFor(String output) {
		String k = Names.key(output);
		Recipe r = custom.get(k);
		if (r != null) return r;
		r = lookup.apply(output);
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
		for (String c : CANDIDATES) all.put(Names.key(c), c);
		custom.values().forEach(r -> all.put(Names.key(r.output()), r.output()));
		return all.values();
	}

	public List<String> targetsFor(String base) {
		Set<String> words = significantWords(base);
		List<String> out = new ArrayList<>();
		for (String o : outputs()) {
			boolean related = custom.containsKey(Names.key(o));
			for (String w : significantWords(o)) related |= words.contains(w);
			if (related && baseCost(o, base) > 0) out.add(o);
		}
		out.sort(Comparator.comparingLong(o -> baseCost(o, base)));
		return out;
	}

	private static Set<String> significantWords(String name) {
		Set<String> out = new java.util.HashSet<>();
		for (String w : Names.clean(name).toLowerCase(Locale.ROOT).split("\\s+")) {
			if (w.length() >= 3 && !COMMON_WORDS.contains(w)) out.add(w);
		}
		return out;
	}
}
