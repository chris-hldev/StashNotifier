package dev.sus.util;

import java.util.Locale;

public final class Fmt {
	private Fmt() {}

	public static String commas(long n) {
		return String.format(Locale.ROOT, "%,d", n);
	}

	public static String compact(double n) {
		double abs = Math.abs(n);
		if (abs >= 1e9) return trim(n / 1e9) + "B";
		if (abs >= 1e6) return trim(n / 1e6) + "M";
		if (abs >= 1e3) return trim(n / 1e3) + "k";
		if (abs >= 10 || n == Math.rint(n)) return String.valueOf(Math.round(n));
		return String.format(Locale.ROOT, "%.1f", n);
	}

	private static String trim(double v) {
		String s = String.format(Locale.ROOT, Math.abs(v) >= 100 ? "%.0f" : Math.abs(v) >= 10 ? "%.1f" : "%.2f", v);
		if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
		return s;
	}

	public static String duration(long ms) {
		long s = Math.max(0, ms / 1000);
		long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
		if (h >= 24) return String.format(Locale.ROOT, "%dd %02dh", h / 24, h % 24);
		if (h > 0) return String.format(Locale.ROOT, "%dh %02dm", h, m);
		return String.format(Locale.ROOT, "%dm %02ds", m, sec);
	}

	public static String percent(double fraction) {
		return String.format(Locale.ROOT, "%.1f%%", fraction * 100);
	}

	public static long parseAmount(String s) {
		if (s == null) return -1;
		String t = s.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("_", "");
		if (t.isEmpty()) return -1;
		double mult = 1;
		char last = t.charAt(t.length() - 1);
		switch (last) {
			case 'k' -> mult = 1e3;
			case 'm' -> mult = 1e6;
			case 'b' -> mult = 1e9;
			default -> {}
		}
		if (mult != 1) t = t.substring(0, t.length() - 1);
		try {
			double v = Double.parseDouble(t) * mult;
			return v < 0 ? -1 : Math.round(v);
		} catch (NumberFormatException e) {
			return -1;
		}
	}
}
