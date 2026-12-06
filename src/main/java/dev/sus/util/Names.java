package dev.sus.util;

import java.util.Locale;
import java.util.regex.Pattern;

public final class Names {
	private static final Pattern FORMATTING = Pattern.compile("§.");
	private static final Pattern LEADING_SYMBOLS = Pattern.compile("^[^\\p{L}\\p{N}\\[]+");
	private static final Pattern SPACES = Pattern.compile("\\s+");

	private Names() {}

	public static String clean(String raw) {
		if (raw == null) return "";
		String s = FORMATTING.matcher(raw).replaceAll("");
		s = SPACES.matcher(s).replaceAll(" ").trim();
		s = LEADING_SYMBOLS.matcher(s).replaceAll("");
		return s.trim();
	}

	public static String key(String raw) {
		return clean(raw).toLowerCase(Locale.ROOT);
	}
}
