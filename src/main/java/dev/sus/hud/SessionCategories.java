package dev.sus.hud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

public final class SessionCategories {
	public static final String COLLECTIONS = "Collections";
	public static final String GEMSTONES = "Gemstones";
	public static final String OTHER = "Other Items";
	static final double MINOR_SHARE = 0.01;

	private static final Pattern GEMSTONE = Pattern.compile("^(Rough|Flawed|Fine|Flawless|Perfect) .+ Gemstone$");

	public record ItemGain(String name, long gain, double rate, double coinsPerHour) {}

	public record Category(String name, List<ItemGain> items, long totalGain, double totalCoinsPerHour) {}

	private SessionCategories() {}

	public static boolean isGemstone(String name) {
		return name != null && GEMSTONE.matcher(name).matches();
	}

	public static List<Category> group(List<ItemGain> items) {
		double total = 0;
		for (ItemGain i : items) total += coins(i);

		List<ItemGain> collections = new ArrayList<>();
		List<ItemGain> gems = new ArrayList<>();
		List<ItemGain> other = new ArrayList<>();
		for (ItemGain i : items) {
			if (isGemstone(i.name())) gems.add(i);
			else if (total <= 0 || coins(i) >= total * MINOR_SHARE) collections.add(i);
			else other.add(i);
		}

		List<Category> out = new ArrayList<>();
		add(out, COLLECTIONS, collections);
		add(out, GEMSTONES, gems);
		add(out, OTHER, other);
		return out;
	}

	private static double coins(ItemGain i) {
		return Double.isNaN(i.coinsPerHour()) || i.coinsPerHour() < 0 ? 0 : i.coinsPerHour();
	}

	private static void add(List<Category> out, String name, List<ItemGain> items) {
		if (items.isEmpty()) return;
		items.sort(Comparator.comparingDouble(SessionCategories::coins).reversed()
			.thenComparing(Comparator.comparingLong(ItemGain::gain).reversed()));
		long gain = 0;
		double coins = 0;
		for (ItemGain i : items) {
			gain += i.gain();
			coins += coins(i);
		}
		out.add(new Category(name, List.copyOf(items), gain, coins));
	}
}
