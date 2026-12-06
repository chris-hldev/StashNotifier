package dev.sus.track;

import dev.sus.util.Names;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SackText {
	private SackText() {}

	public record Delta(String name, long amount, String sack) {}

	public record Tier(String tier, long amount) {}

	public enum SackKind { REGULAR, ENCHANTED }

	private static final Pattern HEADER = Pattern.compile("^\\[Sacks] [+-][\\d,]+ items?");
	private static final Pattern WINDOW = Pattern.compile("\\(Last (\\d+)s\\.?\\)");
	private static final Pattern LINE = Pattern.compile("^([+-][\\d,]+) (.+?)(?: \\(([^()]*Sack[^()]*)\\))?$");
	private static final Pattern STORED = Pattern.compile("(?i)\\bStored:?\\s*([\\d,.]+\\s*[kmb]?)");
	private static final Pattern GEM_TIER = Pattern.compile("^(Rough|Flawed|Fine|Flawless|Perfect): ([\\d,]+)");

	public static SackKind sackKind(String title) {
		String t = title.replaceAll("§.", "");
		if (!t.contains("Sack") || t.contains("Sack of Sacks")) return null;
		return t.contains("Enchanted") ? SackKind.ENCHANTED : SackKind.REGULAR;
	}

	public static boolean isSackMessage(String plain) {
		return HEADER.matcher(plain.trim()).find();
	}

	public static int windowSeconds(String plain) {
		Matcher m = WINDOW.matcher(plain);
		return m.find() ? Integer.parseInt(m.group(1)) : 0;
	}

	public static List<Delta> parseHover(String hoverText) {
		List<Delta> out = new ArrayList<>();
		for (String rawLine : hoverText.split("\\R")) {
			String line = rawLine.replaceAll("§.", "").replaceAll("\\s+", " ").trim();
			Matcher m = LINE.matcher(line);
			if (!m.matches()) continue;
			long amount;
			try {
				amount = Long.parseLong(m.group(1).replace(",", "").replace("+", ""));
			} catch (NumberFormatException e) {
				continue;
			}
			String name = Names.clean(m.group(2));
			if (name.isEmpty() || amount == 0) continue;
			out.add(new Delta(name, amount, m.group(3) == null ? "" : m.group(3)));
		}
		return out;
	}

	public static long parseStored(String loreLine) {
		Matcher m = STORED.matcher(loreLine.replaceAll("§.", "").trim());
		if (!m.find()) return -1;
		String v = m.group(1).replace(" ", "");
		if (v.isEmpty() || !Character.isDigit(v.charAt(0))) return -1;
		if (Character.isLetter(v.charAt(v.length() - 1))) {
			return dev.sus.util.Fmt.parseAmount(v);
		}
		try {
			return Long.parseLong(v.replace(",", "").replace(".", ""));
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	public static Tier parseGemTier(String loreLine) {
		Matcher m = GEM_TIER.matcher(loreLine.replaceAll("§.", "").trim());
		if (!m.find()) return null;
		return new Tier(m.group(1), Long.parseLong(m.group(2).replace(",", "")));
	}

	public static String gemItemName(String sackEntryName, String tier) {
		String base = Names.clean(sackEntryName).replaceAll("(?i)\\s*Gemstones?$", "").trim();
		return tier + " " + base + " Gemstone";
	}
}
