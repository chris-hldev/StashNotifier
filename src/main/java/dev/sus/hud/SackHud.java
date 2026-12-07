package dev.sus.hud;

import dev.sus.client.StashNotifierClient;
import dev.sus.config.StashConfig;
import dev.sus.craft.IngredientProgress;
import dev.sus.craft.RecipeService;
import dev.sus.price.PriceService;
import dev.sus.track.SkyblockDetector;
import dev.sus.track.TrackerState;
import dev.sus.util.Fmt;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class SackHud {
	private static final int PAD = 4;
	private static final int SESSION_ROWS = 15;
	private static final int C_TITLE = 0xFFFFFF55;
	private static final int C_LABEL = 0xFFAAAAAA;
	private static final int C_DIM = 0xFF555555;
	private static final int C_ITEM = 0xFFFFAA00;
	private static final int C_VALUE = 0xFFFFFFFF;
	private static final int C_TIME = 0xFFFFFF55;
	private static final int C_GAIN = 0xFF55FF55;
	private static final int C_COINS = 0xFFFFAA00;
	private static final int C_WARN = 0xFFFF5555;
	private static final int C_CRAFT = 0xFF55FFFF;
	private static final int C_PREVIEW_BG = 0x30FFFFFF;

	private record Seg(String text, int color, boolean bold) {
		Seg(String text, int color) {
			this(text, color, false);
		}

		Component component() {
			Component c = Component.literal(text);
			return bold ? c.copy().withStyle(ChatFormatting.BOLD) : c;
		}
	}

	private static final class Line {
		final List<Seg> segs = new ArrayList<>();

		Line add(String text, int color) {
			segs.add(new Seg(text, color));
			return this;
		}

		Line bold(String text, int color) {
			segs.add(new Seg(text, color, true));
			return this;
		}

		Line label(String label, String value, int valueColor) {
			if (!segs.isEmpty()) segs.add(new Seg("  ", C_LABEL));
			segs.add(new Seg(label + ": ", C_LABEL));
			segs.add(new Seg(value, valueColor));
			return this;
		}
	}

	static int lastX, lastY, lastW, lastH;

	private SackHud() {}

	public static void render(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.gui.screen() instanceof HudEditScreen) return;
		StashConfig cfg = StashConfig.get();
		if (!SkyblockDetector.active() || (cfg.enabledTracked().isEmpty() && !TrackerState.get().sessionRunning())) return;
		draw(g, false);
	}

	static void draw(GuiGraphicsExtractor g, boolean preview) {
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		StashConfig cfg = StashConfig.get();
		List<Line> lines = buildLines(cfg, preview);

		int w = 0;
		for (Line line : lines) {
			int lw = 0;
			for (Seg s : line.segs) lw += font.width(s.component());
			w = Math.max(w, lw);
		}
		int lineH = font.lineHeight + 1;
		int h = lines.size() * lineH - 1;
		float scale = cfg.hud.scale;

		int scaledW = Math.round((w + PAD * 2) * scale);
		int scaledH = Math.round((h + PAD * 2) * scale);
		int x = Math.max(0, Math.min(cfg.hud.x, g.guiWidth() - scaledW));
		int y = Math.max(0, Math.min(cfg.hud.y, g.guiHeight() - scaledH));
		lastX = x;
		lastY = y;
		lastW = scaledW;
		lastH = scaledH;

		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(scale, scale);
		int bg = cfg.hud.backgroundStyle.color;
		if (bg == 0 && preview) bg = C_PREVIEW_BG;
		if (bg != 0) g.fill(0, 0, w + PAD * 2, h + PAD * 2, bg);
		int ly = PAD;
		for (Line line : lines) {
			int lx = PAD;
			for (Seg s : line.segs) {
				Component c = s.component();
				g.text(font, c, lx, ly, s.color(), true);
				lx += font.width(c);
			}
			ly += lineH;
		}
		g.pose().popMatrix();
	}

	private static List<Line> buildLines(StashConfig cfg, boolean preview) {
		TrackerState state = TrackerState.get();
		long now = System.currentTimeMillis();
		boolean goal = cfg.general.mode == StashConfig.Mode.GOAL;
		List<Line> out = new ArrayList<>();

		out.add(new Line().bold("Stash Tracker", C_TITLE));
		out.add(new Line().add(" ", C_LABEL)
			.label("Mode", goal ? "Goal" : "Session", C_VALUE)
			.label("Prices", switch (cfg.general.priceMode) {
				case INSTA -> "BZ Insta-Sell";
				case OFFER -> "BZ Sell Offer";
				case NPC -> "NPC";
			}, C_VALUE));
		Line time = new Line().add(" ", C_LABEL).label("Time", Fmt.duration(state.activeMs(now)), C_TIME);
		if (state.isIdle(now)) time.add(" (Paused)", C_DIM);
		out.add(time);
		long next = state.nextSackMessageInMs(now);
		if (next >= 0) {
			out.add(new Line().add(" ", C_LABEL).label("Next Sack Message",
				next < 1_000 ? "Due Now" : "~" + (next + 999) / 1000 + "s", C_TIME));
		}

		List<StashConfig.Tracked> tracked = cfg.enabledTracked();
		if (tracked.isEmpty()) {
			if (state.sessionRunning()) addSessionGains(out, state, preview || Minecraft.getInstance().gui.screen() instanceof InventoryScreen);
			else if (preview) out.add(new Line().add(cfg.tracked.isEmpty()
				? " No items tracked. Use /stash items or /stash session start."
				: " All tracked items are turned off. Use /stash items to turn them on.", C_LABEL));
			return out;
		}

		double totalCoins = 0;
		boolean anyPriced = false;
		List<IngredientProgress> recipes = new ArrayList<>();
		for (StashConfig.Tracked t : tracked) {
			if (IngredientProgress.active(t)) {
				out.add(new Line());
				IngredientProgress p = addIngredientBlock(out, t, now);
				if (p.status() == RecipeService.Status.FOUND) recipes.add(p);
				continue;
			}
			TrackerState.Entry e = state.entry(t.name);
			double rate = state.ratePerHour(e);
			double price = PriceService.price(t.name);
			long predicted = state.predicted(e, now);
			Long total = state.displayTotal(e, now);
			String approx = predicted > 0 ? "~" : "";
			long sessionGain = e.sessionGain + predicted;

			out.add(new Line());

			Line head = new Line().add(" " + e.name + ": ", C_ITEM);
			if (!goal) {
				head.add(approx + "+" + Fmt.commas(sessionGain), sessionGain > 0 ? C_GAIN : C_VALUE);
			} else if (total == null) {
				head.add("Unknown", C_WARN);
			} else if (t.goal != null && t.goal > 0) {
				double frac = Math.min(1.0, total / (double) t.goal);
				head.add(approx + Fmt.commas(total), C_VALUE).add(" / ", C_DIM).add(Fmt.commas(t.goal), C_VALUE)
					.add(" (" + Fmt.percent(frac) + ")", frac >= 1 ? C_GAIN : C_LABEL);
			} else {
				head.add(approx + Fmt.commas(total), C_VALUE);
			}
			out.add(head);

			if (goal) {
				Line src = new Line().add("   ", C_LABEL);
				if (e.sackTotal == null) src.label("Sacks", "Open its sack once", C_WARN);
				else src.label("Sacks", approx + Fmt.commas(e.sackTotal + predicted), C_VALUE);
				src.label("Inventory", Fmt.commas(e.invCount), C_VALUE);
				if (e.storageCount > 0) src.label("Storage", Fmt.commas(e.storageCount), C_VALUE);
				out.add(src);
			}

			Line rates = new Line().add("   ", C_LABEL).label("Rate", Fmt.compact(rate) + "/h", C_GAIN);
			if (!Double.isNaN(price)) {
				double coins = rate * price;
				totalCoins += coins;
				anyPriced = true;
				rates.label("Coins", Fmt.compact(coins) + "/h", C_COINS);
			}
			if (goal && total != null && t.goal != null && total < t.goal && rate > 0) {
				rates.label("ETA", Fmt.duration((long) ((t.goal - total) / rate * 3_600_000)), C_TIME);
			}
			if (rate > 0 && state.isPaused(e, now)) rates.add(" (Paused)", C_DIM);
			out.add(rates);

			if (t.craftTarget != null) {
				long cost = StashNotifierClient.CRAFTS.baseCost(t.craftTarget, t.name);
				Line craft = new Line().add("   ", C_LABEL);
				if (cost <= 0) {
					craft.label("Craft", t.craftTarget + " (Unknown Recipe)", C_WARN);
				} else {
					long have = goal && total != null ? total : sessionGain;
					double crafts = have / (double) cost;
					long whole = (long) crafts;
					craft.label("Craft", String.format(Locale.ROOT, crafts >= 100 ? "%.0f" : "%.2f", crafts) + "x "
						+ t.craftTarget, crafts >= 1 ? C_GAIN : C_CRAFT);
					craft.label("Next", Fmt.percent(crafts - whole), C_VALUE);
					if (rate > 0) {
						long need = cost * (whole + 1) - have;
						craft.label("ETA", Fmt.duration((long) (need / rate * 3_600_000)), C_TIME);
					}
				}
				out.add(craft);
			}
		}

		if (recipes.size() >= 2) addCombinedMaterials(out, IngredientProgress.combined(recipes));

		String status = PriceService.status();
		if (!status.isEmpty() && tracked.stream().allMatch(IngredientProgress::active)) status = "";
		if (!status.isEmpty()) {
			out.add(new Line());
			out.add(new Line().add(" " + status, C_DIM));
		} else if (anyPriced && tracked.size() > 1) {
			out.add(new Line());
			out.add(new Line().add(" ", C_LABEL).label("Total Coins", Fmt.compact(totalCoins) + "/h", C_COINS));
		}
		return out;
	}

	private static void addCombinedMaterials(List<Line> out, List<IngredientProgress.Row> rows) {
		out.add(new Line());
		out.add(new Line().add(" All Recipes:", C_ITEM));
		for (IngredientProgress.Row row : rows) {
			Line l = new Line().add("   " + row.name() + ": ", C_LABEL)
				.add(amount(row.have()), row.done() ? C_GAIN : C_VALUE)
				.add(" / ", C_DIM)
				.add(amount(row.need()), C_VALUE)
				.add(" (" + Fmt.percent(row.fraction()) + ")", row.done() ? C_GAIN : C_LABEL);
			if (row.done()) l.add("  ✔ Done", C_GAIN);
			else {
				if (row.ratePerHour() > 0) l.label("Rate", Fmt.compact(row.ratePerHour()) + "/h", C_GAIN);
				if (row.etaMs() > 0) l.label("ETA", Fmt.duration(row.etaMs()), C_TIME);
			}
			out.add(l);
		}
	}

	private static IngredientProgress addIngredientBlock(List<Line> out, StashConfig.Tracked t, long now) {
		IngredientProgress p = IngredientProgress.of(t, now, true);
		Line head = new Line().add(" " + t.name + ": ", C_ITEM);
		switch (p.status()) {
			case LOADING -> {
				out.add(head.add("Loading Recipe...", C_DIM));
				return p;
			}
			case NONE, UNKNOWN_ITEM -> {
				out.add(head.add("No Recipe Found", C_WARN));
				return p;
			}
			case FOUND -> {}
		}
		boolean complete = p.fraction() >= 1;
		head.add(Fmt.percent(p.fraction()), complete ? C_GAIN : C_VALUE);
		head.label("Can Craft", Fmt.commas(p.canCraft()) + " / " + Fmt.commas(p.wanted()), complete ? C_GAIN : C_VALUE);
		out.add(head);
		if (!complete && p.limiting() != null) {
			out.add(new Line().add("   ", C_LABEL).label("Limited By", p.limiting(), C_WARN));
		}

		for (IngredientProgress.Row row : p.rows()) {
			String indent = "   " + "  ".repeat(Math.max(0, row.depth() - 1));
			Line l = new Line().add(indent + row.name() + ": ", row.leaf() ? C_LABEL : C_CRAFT)
				.add(amount(row.have()), row.done() ? C_GAIN : C_VALUE)
				.add(" / ", C_DIM)
				.add(amount(row.need()), C_VALUE)
				.add(" (" + Fmt.percent(row.fraction()) + ")", row.done() ? C_GAIN : C_LABEL);
			l.label("Can Craft", Fmt.commas(row.canCraft()), row.canCraft() >= p.wanted() ? C_GAIN : C_VALUE);
			if (row.done()) l.add("  ✔ Done", C_GAIN);
			else if (row.leaf()) {
				if (row.ratePerHour() > 0) l.label("Rate", Fmt.compact(row.ratePerHour()) + "/h", C_GAIN);
				if (row.etaMs() > 0) l.label("ETA", Fmt.duration(row.etaMs()), C_TIME);
				if (row.ratePerHour() > 0 && row.paused()) l.add(" (Paused)", C_DIM);
			}
			out.add(l);
		}
		if (p.coins() > 0) out.add(new Line().add("   ", C_LABEL).label("Coins", Fmt.compact(p.coins()), C_COINS));
		if (!complete) {
			Line eta = new Line().add("   ", C_LABEL);
			if (p.etaMs() > 0) eta.label("ETA", Fmt.duration(p.etaMs()), C_TIME);
			else eta.label("ETA", "Unknown", C_DIM).add(" (no rate for " + String.join(", ", p.noRate()) + ")", C_DIM);
			out.add(eta);
		}
		return p;
	}

	private static void addSessionGains(List<Line> out, TrackerState state, boolean expanded) {
		List<SessionCategories.ItemGain> gains = new ArrayList<>();
		long now = System.currentTimeMillis();
		for (TrackerState.Entry e : state.topSessionGains(Integer.MAX_VALUE)) {
			double rate = state.ratePerHour(e);
			double price = PriceService.price(e.name);
			gains.add(new SessionCategories.ItemGain(e.name, e.sessionGain + state.predicted(e, now), rate,
				rate > 0 && !Double.isNaN(price) ? rate * price : Double.NaN));
		}
		out.add(new Line());
		if (gains.isEmpty()) {
			out.add(new Line().add(" Waiting for items...", C_DIM));
			return;
		}
		double totalCoins = 0;
		for (SessionCategories.Category c : SessionCategories.group(gains)) {
			totalCoins += c.totalCoinsPerHour();
			Line head = new Line().add(" " + c.name() + ": ", C_ITEM).add("+" + Fmt.commas(c.totalGain()), C_GAIN);
			if (!c.name().equals(SessionCategories.GEMSTONES) || c.items().size() > 1) {
				head.add("  " + c.items().size() + (c.items().size() == 1 ? " item" : " items"), C_DIM);
			}
			if (c.totalCoinsPerHour() > 0) head.label("Coins", Fmt.compact(c.totalCoinsPerHour()) + "/h", C_COINS);
			out.add(head);
			if (!expanded) continue;
			int shown = 0;
			for (SessionCategories.ItemGain i : c.items()) {
				if (shown++ == SESSION_ROWS) {
					out.add(new Line().add("   +" + (c.items().size() - SESSION_ROWS) + " more", C_DIM));
					break;
				}
				Line l = new Line().add("   " + i.name() + ": ", C_LABEL).add("+" + Fmt.commas(i.gain()), C_GAIN);
				if (i.rate() > 0) l.label("Rate", Fmt.compact(i.rate()) + "/h", C_GAIN);
				if (!Double.isNaN(i.coinsPerHour())) l.label("Coins", Fmt.compact(i.coinsPerHour()) + "/h", C_COINS);
				out.add(l);
			}
		}
		if (!expanded) out.add(new Line().add("   Open your inventory for details", C_DIM));
		if (totalCoins > 0) {
			out.add(new Line());
			out.add(new Line().add(" ", C_LABEL).label("Total Coins", Fmt.compact(totalCoins) + "/h", C_COINS));
		}
	}

	private static String amount(double v) {
		if (v >= 10_000) return Fmt.compact(v);
		if (Math.abs(v - Math.rint(v)) < 0.05) return Fmt.commas(Math.round(v));
		return String.format(Locale.ROOT, "%.1f", v);
	}
}
