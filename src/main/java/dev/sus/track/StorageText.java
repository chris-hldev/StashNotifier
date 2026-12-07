package dev.sus.track;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class StorageText {
	private static final Pattern FORMATTING = Pattern.compile("§.");
	private static final Pattern ENDER_CHEST = Pattern.compile("^Ender Chest \\((\\d+)/\\d+\\)$");
	private static final Pattern BACKPACK = Pattern.compile("^.*Backpack \\(Slot #(\\d+)\\)$");
	private static final Set<String> NAVIGATION = Set.of("next page", "previous page", "go back", "close", "back");

	private StorageText() {}

	private static String strip(String s) {
		return FORMATTING.matcher(s).replaceAll("").trim();
	}

	public static String pageKey(String title) {
		if (title == null) return null;
		String clean = strip(title);
		Matcher m = ENDER_CHEST.matcher(clean);
		if (m.matches()) return "Ender Chest " + Integer.parseInt(m.group(1));
		m = BACKPACK.matcher(clean);
		if (m.matches()) return "Backpack " + Integer.parseInt(m.group(1));
		return null;
	}

	public static boolean isStoredItem(String name, String itemId, List<String> lore) {
		if (name == null) return false;
		String clean = strip(name);
		if (clean.isEmpty() || NAVIGATION.contains(clean.toLowerCase(Locale.ROOT))) return false;
		if (itemId != null && itemId.endsWith("stained_glass_pane")) return false;
		for (String line : lore) {
			if (strip(line).startsWith("Click to ")) return false;
		}
		return true;
	}
}
