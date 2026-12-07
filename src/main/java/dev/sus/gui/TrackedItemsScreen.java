package dev.sus.gui;

import dev.sus.client.StashNotifierClient;
import dev.sus.config.StashConfig;
import dev.sus.craft.CraftChains;
import dev.sus.craft.IngredientProgress;
import dev.sus.craft.RecipeService;
import dev.sus.price.PriceService;
import dev.sus.track.TrackerState;
import dev.sus.util.Fmt;
import dev.sus.util.Names;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public class TrackedItemsScreen extends Screen {
	private static final int TITLE_Y = 10;
	private static final int ADD_Y = 26;
	private static final int HEADER_Y = ADD_Y + 30;
	private static final int LIST_TOP = HEADER_Y + 12;
	private static final int ROW_H = 26;
	private static final int BOX_H = 18;
	private static final int GAP = 4;
	private static final int X_W = 20;
	private static final int RECIPE_W = 36;
	private static final int SHOW_W = 28;
	private static final int C_OFF = 0xFF777777;
	private static final int C_TEXT = 0xFFFFFFFF;
	private static final int C_SUB = 0xFFAAAAAA;
	private static final int C_GOLD = 0xFFFFAA00;
	private static final int C_BAD = 0xFFFF5555;
	private static final int C_GOOD = 0xFF55FF55;

	private int left, w, nameW, goalW, craftW;
	private int scroll;
	private String addText = "";
	private EditBox addBox;
	private String addCompletion;
	private final Map<EditBox, String> completions = new HashMap<>();

	private final Screen parent;

	public TrackedItemsScreen(Screen parent) {
		super(Component.literal("Tracked Items"));
		this.parent = parent;
	}

	public TrackedItemsScreen() {
		this(null);
	}

	@Override
	protected void init() {
		StashConfig cfg = StashConfig.get();
		completions.clear();

		w = Math.min(width - 20, 420);
		left = (width - w) / 2;

		addBox = new EditBox(font, left + 1, ADD_Y + 1, w - 56 - GAP - 2, BOX_H, Component.literal("Add Item"));
		addBox.setMaxLength(80);
		addBox.setHint(Component.literal("Add an item... (Tab to complete, Enter to add)").withColor(0xFF777777));
		addBox.setValue(addText);
		addBox.setResponder(s -> {
			addText = s;
			addCompletion = complete(s, allKnownNames());
			addBox.setSuggestion(suffix(s, addCompletion));
		});
		addRenderableWidget(addBox);
		addRenderableWidget(Button.builder(Component.literal("Add"), b -> addItem())
			.bounds(left + w - 56, ADD_Y, 56, 20).build());

		nameW = (int) (w * 0.38);
		goalW = (int) (w * 0.17);
		craftW = w - nameW - goalW - X_W - RECIPE_W - SHOW_W - GAP * 5;
		int visible = visibleRows();
		scroll = Math.max(0, Math.min(scroll, Math.max(0, cfg.tracked.size() - visible)));

		for (int i = 0; i < visible && scroll + i < cfg.tracked.size(); i++) {
			StashConfig.Tracked t = cfg.tracked.get(scroll + i);
			int y = LIST_TOP + i * ROW_H;
			addRow(t, y);
		}

		if (parent == null) {
			addRenderableWidget(Button.builder(Component.literal("Settings..."), b -> {
				StashConfig.save();
				minecraft.gui.setScreen(ConfigScreens.settings());
			}).bounds(width / 2 - 124, height - 26, 120, 20).build());
			addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
				.bounds(width / 2 + 4, height - 26, 120, 20).build());
		} else {
			addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
				.bounds(width / 2 - 60, height - 26, 120, 20).build());
		}
	}

	private int goalX() {
		return left + nameW + GAP + 1;
	}

	private int craftX() {
		return goalX() + goalW + GAP;
	}

	private int recipeX() {
		return craftX() + craftW + GAP;
	}

	private int showX() {
		return recipeX() + RECIPE_W + GAP;
	}

	private static String recipeLabel(StashConfig.Tracked t) {
		if (t.ingredients == null) return IngredientProgress.active(t) ? "Auto*" : "Auto";
		return t.ingredients ? "On" : "Off";
	}

	private void addRow(StashConfig.Tracked t, int y) {
		int goalX = goalX();
		int craftX = craftX();
		int boxY = y + (ROW_H - BOX_H) / 2 - 1;
		boolean recipeView = IngredientProgress.active(t);

		EditBox goal = new EditBox(font, goalX, boxY, goalW - 2, BOX_H, Component.literal("Goal"));
		goal.setMaxLength(16);
		goal.setHint(Component.literal(recipeView ? "Crafts" : "Goal").withColor(0xFF777777));
		goal.setValue(t.goal == null ? "" : Fmt.compact(t.goal));
		goal.setTooltip(Tooltip.create(Component.literal(recipeView
			? "The number of this item you want to craft. Leave empty for 1."
			: "The target amount for Goal mode, for example 5000, 512k or 1.5m. Leave empty for no goal.")));
		goal.setResponder(s -> {
			if (s.isBlank()) {
				t.goal = null;
				goal.setTextColor(C_TEXT);
				return;
			}
			long v = Fmt.parseAmount(s);
			if (v > 0) {
				t.goal = v;
				goal.setTextColor(C_TEXT);
			} else {
				goal.setTextColor(C_BAD);
			}
		});
		addRenderableWidget(goal);

		List<String> targets = craftTargetsFor(t.name);
		EditBox craft = new EditBox(font, craftX, boxY, craftW - 2, BOX_H, Component.literal("Craft Target"));
		craft.setMaxLength(80);
		craft.setHint(Component.literal(targets.isEmpty() ? "Craft Target" : "Craft Target (Tab)").withColor(0xFF777777));
		craft.setValue(t.craftTarget == null ? "" : t.craftTarget);
		craft.setTooltip(Tooltip.create(Component.literal(targets.isEmpty()
			? "No known crafts use this item. Add one with /stash compress <output> = <count> <input>."
			: "Shows your progress toward crafting this item. Known targets: " + String.join(", ", targets.subList(0, Math.min(8, targets.size())))
				+ (targets.size() > 8 ? ", …" : ""))));
		craft.setResponder(s -> {
			String c = complete(s, targets);
			completions.put(craft, c);
			craft.setSuggestion(suffix(s, c));
			if (s.isBlank()) {
				t.craftTarget = null;
				craft.setTextColor(C_TEXT);
				return;
			}
			CraftChains.Recipe r = StashNotifierClient.CRAFTS.recipeFor(s);
			if (r != null && StashNotifierClient.CRAFTS.baseCost(s, t.name) > 0) {
				t.craftTarget = r.output();
				craft.setTextColor(C_GOOD);
			} else {
				t.craftTarget = null;
				craft.setTextColor(C_BAD);
			}
		});
		if (t.craftTarget != null) craft.setTextColor(C_GOOD);
		craft.active = !recipeView;
		addRenderableWidget(craft);

		addRenderableWidget(Button.builder(Component.literal(recipeLabel(t)), b -> {
			if (t.ingredients == null) t.ingredients = true;
			else if (t.ingredients) t.ingredients = false;
			else t.ingredients = null;
			StashConfig.save();
			rebuildWidgets();
		}).bounds(recipeX(), boxY - 1, RECIPE_W, 20).tooltip(Tooltip.create(Component.literal(
			"Tracks this item's recipe ingredients instead of the item itself. Useful for items that cannot go in "
				+ "a sack, such as minions or gear.\nAuto: Enabled when the item has a recipe and has never been seen in a sack "
				+ "(Auto* means it is currently enabled).\nOn: Always enabled.\nOff: Never enabled."))).build());

		addRenderableWidget(Button.builder(Component.literal(t.enabled ? "On" : "Off"), b -> {
			t.enabled = !t.enabled;
			StashConfig.save();
			rebuildWidgets();
		}).bounds(showX(), boxY - 1, SHOW_W, 20).tooltip(Tooltip.create(Component.literal(
			"Turns this item on or off without removing it. Items that are off are hidden from the HUD and send no alerts, "
				+ "but keep their goal, recipe and saved amounts."))).build());

		addRenderableWidget(Button.builder(Component.literal("✕"), b -> {
			StashConfig.get().tracked.remove(t);
			StashConfig.save();
			rebuildWidgets();
		}).bounds(left + w - X_W, boxY - 1, X_W, 20).tooltip(Tooltip.create(Component.literal("Stop tracking " + t.name))).build());
	}

	private int visibleRows() {
		return Math.max(1, (height - 36 - LIST_TOP) / ROW_H);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		StashConfig cfg = StashConfig.get();
		TrackerState state = TrackerState.get();
		long now = System.currentTimeMillis();

		g.centeredText(font, "Stash Notifier - Tracked Items", width / 2, TITLE_Y, C_TEXT);

		g.text(font, "Item", left + 4, HEADER_Y, C_SUB, false);
		g.text(font, "Goal", goalX() + 4, HEADER_Y, C_SUB, false);
		g.text(font, "Craft Target", craftX() + 4, HEADER_Y, C_SUB, false);
		g.text(font, "Recipe", recipeX() + 2, HEADER_Y, C_SUB, false);
		g.text(font, "Shown", showX(), HEADER_Y, C_SUB, false);
		g.fill(left, HEADER_Y + font.lineHeight + 1, left + w, HEADER_Y + font.lineHeight + 2, 0x60FFFFFF);

		if (cfg.tracked.isEmpty()) {
			g.centeredText(font, "No items are tracked yet. Type an item name above and press Enter.", width / 2, LIST_TOP + 10, C_SUB);
			g.centeredText(font, "Open any sack menu once and its contents will be saved.", width / 2, LIST_TOP + 22, C_SUB);
			return;
		}

		int visible = visibleRows();
		int textH = font.lineHeight * 2 + 1;
		for (int i = 0; i < visible && scroll + i < cfg.tracked.size(); i++) {
			StashConfig.Tracked t = cfg.tracked.get(scroll + i);
			TrackerState.Entry e = state.entry(t.name);
			int y = LIST_TOP + i * ROW_H;
			int ty = y + (ROW_H - textH) / 2;
			g.text(font, font.plainSubstrByWidth(t.name, nameW - 6), left + 4, ty, t.enabled ? C_GOLD : C_OFF, true);

			String info;
			int infoColor = C_SUB;
			if (IngredientProgress.active(t)) {
				IngredientProgress p = IngredientProgress.of(t, now);
				info = switch (p.status()) {
					case LOADING -> "Recipe: Loading...";
					case NONE, UNKNOWN_ITEM -> "Recipe: None Found";
					case FOUND -> "Recipe: " + p.rows().stream().filter(row -> row.depth() == 1).count() + " Ingredients  "
						+ Fmt.percent(p.fraction()) + "  Can Craft: " + Fmt.commas(p.canCraft());
				};
				if (p.status() != RecipeService.Status.FOUND && p.status() != RecipeService.Status.LOADING) infoColor = C_BAD;
			} else {
				String sacks = e.sackTotal == null ? "Sacks: ?" : "Sacks: " + Fmt.compact(e.sackTotal)
					+ (e.sackSyncedAt > 0 ? " (" + ago(now - e.sackSyncedAt) + ")" : "");
				info = sacks + "  Inventory: " + Fmt.compact(e.invCount) + "  Session: +" + Fmt.compact(e.sessionGain);
				if (e.sackTotal == null) infoColor = C_BAD;
			}
			if (!t.enabled) {
				info = "Off - " + info;
				infoColor = C_OFF;
			}
			g.text(font, font.plainSubstrByWidth(info, nameW - 6), left + 4, ty + font.lineHeight + 1, infoColor, false);
		}

		if (cfg.tracked.size() > visible) {
			String s = (scroll + 1) + "-" + Math.min(cfg.tracked.size(), scroll + visible) + " of " + cfg.tracked.size() + " (Scroll for more)";
			g.text(font, s, left, height - 20, C_SUB, false);
		}
		String status = PriceService.status();
		if (!status.isEmpty()) g.text(font, status, left + w - font.width(status), height - 20, C_SUB, false);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractBackground(g, mouseX, mouseY, delta);
		int rows = Math.min(visibleRows(), StashConfig.get().tracked.size() - scroll);
		for (int i = 0; i < rows; i++) {
			int y = LIST_TOP + i * ROW_H;
			g.fill(left, y, left + w, y + ROW_H, i % 2 == 0 ? 0x50000000 : 0x28000000);
		}
	}

	private static String ago(long ms) {
		long m = ms / 60_000;
		if (m < 1) return "just now";
		if (m < 60) return m + "m ago";
		if (m < 48 * 60) return (m / 60) + "h ago";
		return (m / 1440) + "d ago";
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (getFocused() instanceof EditBox box) {
			if (key == GLFW.GLFW_KEY_TAB) {
				String c = box == addBox ? addCompletion : completions.get(box);
				if (c != null && !c.equalsIgnoreCase(box.getValue())) {
					box.setValue(c);
					box.moveCursorToEnd(false);
					return true;
				}
			}
			if (box == addBox && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
				addItem();
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double sx, double sy) {
		int max = Math.max(0, StashConfig.get().tracked.size() - visibleRows());
		int next = Math.max(0, Math.min(max, scroll - (int) Math.signum(sy)));
		if (next != scroll) {
			scroll = next;
			rebuildWidgets();
		}
		return true;
	}

	private void addItem() {
		String typed = Names.clean(addText);
		if (typed.isEmpty()) return;
		String name = canonical(typed);
		StashConfig cfg = StashConfig.get();
		if (cfg.findTracked(name) == null) {
			cfg.tracked.add(new StashConfig.Tracked(name));
			StashConfig.save();
			scroll = Math.max(0, cfg.tracked.size() - visibleRows());
		}
		addText = "";
		rebuildWidgets();
		setFocused(addBox);
	}

	@Override
	public void onClose() {
		StashNotifierClient.saveTotals();
		StashConfig.save();
		if (parent != null) minecraft.gui.setScreen(parent);
		else super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private static List<String> allKnownNames() {
		Map<String, String> seen = new TreeMap<>();
		TrackerState.get().all().forEach(e -> seen.put(Names.key(e.name), e.name));
		Map<String, String> api = new TreeMap<>();
		PriceService.knownNames().forEach(n -> api.putIfAbsent(Names.key(n), n));
		List<String> out = new ArrayList<>(seen.values());
		api.forEach((k, v) -> {
			if (!seen.containsKey(k)) out.add(v);
		});
		return out;
	}

	private static List<String> craftTargetsFor(String item) {
		return StashNotifierClient.CRAFTS.targetsFor(item);
	}

	private static String complete(String typed, List<String> candidates) {
		if (typed.isBlank()) return null;
		String t = typed.toLowerCase(Locale.ROOT);
		for (String c : candidates) if (c.toLowerCase(Locale.ROOT).startsWith(t)) return c;
		return null;
	}

	private static String suffix(String typed, String completion) {
		if (completion == null || completion.length() <= typed.length()) return null;
		return completion.substring(typed.length());
	}

	private static String canonical(String typed) {
		String k = Names.key(typed);
		for (String n : allKnownNames()) if (Names.key(n).equals(k)) return n;
		return typed;
	}
}
