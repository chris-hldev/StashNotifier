package dev.sus.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.annotations.Expose;
import dev.sus.StashNotifier;
import dev.sus.craft.CraftChains;
import dev.sus.gui.ConfigScreens;
import dev.sus.track.GoalAlerts;
import dev.sus.track.ItemRate;
import dev.sus.util.Names;
import io.github.notenoughupdates.moulconfig.Config;
import io.github.notenoughupdates.moulconfig.annotations.Category;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorInfoText;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;
import io.github.notenoughupdates.moulconfig.common.text.StructuredText;
import io.github.notenoughupdates.moulconfig.platform.MoulConfigPlatform;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class StashConfig extends Config {
	public enum Mode {
		SESSION("Session"),
		GOAL("Goal");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	public enum PriceMode {
		INSTA("Bazaar Insta-Sell"),
		OFFER("Bazaar Sell Offer"),
		NPC("NPC Sell Price");

		private final String label;

		PriceMode(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	public enum Background {
		NONE("None", 0),
		GREY("Grey", 0x90505050),
		DARK("Dark", 0x90000000);

		private final String label;
		public final int color;

		Background(String label, int color) {
			this.label = label;
			this.color = color;
		}

		public Background next() {
			return values()[(ordinal() + 1) % values().length];
		}

		@Override
		public String toString() {
			return label;
		}
	}

	public static class General {
		@Expose
		@ConfigOption(name = "Enabled", desc = "Turns all tracking and the HUD on or off.")
		@ConfigEditorBoolean
		public boolean enabled = true;

		@Expose
		@ConfigOption(name = "Only On SkyBlock", desc = "Only track items and show the HUD while you are on Hypixel SkyBlock. "
			+ "Turn this off to use the mod elsewhere, for example in lobbies or on other servers.")
		@ConfigEditorBoolean
		public boolean onlyOnSkyblock = true;

		@Expose
		@ConfigOption(name = "Mode", desc = "§eSession§7: Shows items gained since you started tracking or last reset.\n"
			+ "§eGoal§7: Shows everything you own (sacks and inventory) compared to each item's goal.")
		@ConfigEditorDropdown
		public Mode mode = Mode.SESSION;

		@Expose
		@ConfigOption(name = "Price Source", desc = "The price used to calculate coins per hour.\n"
			+ "§eBazaar Sell Offer§7: Roughly what a sell offer would earn.\n"
			+ "§eBazaar Insta-Sell§7: What you would earn by selling instantly.\n"
			+ "§eNPC Sell Price§7: What an NPC pays. Recommended for Ironman profiles.")
		@ConfigEditorDropdown
		public PriceMode priceMode = PriceMode.OFFER;

		@Expose
		@ConfigOption(name = "Count Inventory", desc = "Includes items in your inventory. They are added to Goal totals, "
			+ "and picking items up counts as a gain. Moving items while a menu is open is ignored.")
		@ConfigEditorBoolean
		public boolean countInventory = true;

		@Expose
		@ConfigOption(name = "Count Ender Chest and Backpacks", desc = "Includes items stored in your Ender Chest pages and backpacks "
			+ "in Goal totals and recipe progress. Open each page once so its contents are saved. Moving items into storage is never counted as a gain.")
		@ConfigEditorBoolean
		public boolean countStorage = true;

		@Expose
		@ConfigOption(name = "Hide Sack Messages", desc = "Hides Hypixel's §e[Sacks] +N items§7 chat messages. "
			+ "They are still read by this mod, so tracking keeps working. Hypixel's Sack Notifications setting must stay on.")
		@ConfigEditorBoolean
		public boolean hideSackMessages = false;

		@Expose
		@ConfigOption(name = "Sack Sync Messages", desc = "Shows a message above your hotbar "
			+ "whenever the contents of a sack menu are saved.")
		@ConfigEditorBoolean
		public boolean syncMessages = true;

		@Expose
		@ConfigOption(name = "Idle Timeout (seconds)", desc = "If an item gets no gains for this long, its timer and rate pause on their own "
			+ "while other items keep going. Rates use the last 5 minutes of active time for each item.")
		@ConfigEditorSlider(minValue = 30, maxValue = 900, minStep = 30)
		public int idleTimeoutSeconds = 180;

		@Expose
		@ConfigOption(name = "Goal Completed Title", desc = "Shows §aGoal Completed!§7 in the middle of the screen "
			+ "when a tracked item reaches its goal, or when you have everything needed for a recipe.")
		@ConfigEditorBoolean
		public boolean goalTitle = true;

		@Expose
		@ConfigOption(name = "Goal Completed Sound", desc = "Plays a sound when a goal is completed.")
		@ConfigEditorBoolean
		public boolean goalSound = true;

		@Expose
		@ConfigOption(name = "Ingredient Done Alerts", desc = "Sends a chat message with a short sound when you have enough of one "
			+ "ingredient for a tracked recipe. The sound follows the Goal Completed Sound setting.")
		@ConfigEditorBoolean
		public boolean ingredientAlerts = true;

		@ConfigOption(name = "Test Goal Alert", desc = "Shows the Goal Completed title and plays the sound so you can try it.")
		@ConfigEditorButton(buttonText = "Test")
		public transient Runnable testGoalAlert = GoalAlerts::preview;

		@Expose
		@ConfigOption(name = "Debug: Save Sack Menus", desc = "When a sack menu is opened, saves every item's name and lore to "
			+ "§econfig/stashnotifier/menu-dumps§7. Enable this if a sack is not being detected, then send the file.")
		@ConfigEditorBoolean
		public boolean dumpSackMenus = false;

		@ConfigOption(name = "Reset Session", desc = "Resets all session gains and the timer. Saved sack amounts are kept.")
		@ConfigEditorButton(buttonText = "Reset")
		public transient Runnable resetSession = ConfigScreens::resetSession;

		@ConfigOption(name = "Refresh Prices", desc = "Downloads the latest item list and Bazaar prices from Hypixel.")
		@ConfigEditorButton(buttonText = "Refresh")
		public transient Runnable refreshPrices = ConfigScreens::refreshPrices;
	}

	public static class Hud {
		@ConfigOption(name = "Edit HUD Position", desc = "Drag the HUD to move it, scroll to resize it, and right-click to change its background.")
		@ConfigEditorButton(buttonText = "Edit")
		public transient Runnable editPosition = ConfigScreens::openHudEditor;

		@Expose
		@ConfigOption(name = "Scale", desc = "The size of the HUD.")
		@ConfigEditorSlider(minValue = 0.5f, maxValue = 3f, minStep = 0.1f)
		public float scale = 1.0f;

		@Expose
		@ConfigOption(name = "Background", desc = "The background drawn behind the HUD.\n"
			+ "§eNone§7: No background.\n"
			+ "§eGrey§7: A see-through grey background.\n"
			+ "§eDark§7: A see-through black background.")
		@ConfigEditorDropdown
		public Background backgroundStyle = Background.GREY;

		@Expose
		public int x = 4;
		@Expose
		public int y = 40;
	}

	public static class Items {
		@ConfigOption(name = "How It Works", desc = "Track any item that goes into your sacks or inventory.\n"
			+ "§7• Open any sack menu once (by right-clicking a sack, using /sacks, or through the Sack of Sacks) and its contents are saved.\n"
			+ "§7• Requires Hypixel's §eSack Notifications§7 setting to be enabled.\n"
			+ "§7• Items that cannot go in sacks, such as minions, can track their recipe ingredients instead.")
		@ConfigEditorInfoText(infoTitle = "Sack Tracking")
		public transient boolean info;

		@ConfigOption(name = "Tracked Items", desc = "Add or remove items, and set each item's goal, craft target and recipe mode.")
		@ConfigEditorButton(buttonText = "Edit")
		public transient Runnable editItems = ConfigScreens::openTrackedItems;
	}

	@Expose
	@Category(name = "General", desc = "Tracking, Modes and Prices")
	public General general = new General();

	@Expose
	@Category(name = "HUD", desc = "Position and Appearance")
	public Hud hud = new Hud();

	@Expose
	@Category(name = "Tracked Items", desc = "Items, Goals and Craft Targets")
	public Items items = new Items();

	public static class Tracked {
		public String name;
		public Long goal;
		public String craftTarget;
		public Boolean ingredients;
		public boolean enabled = true;

		public Tracked() {}

		public Tracked(String name) {
			this.name = name;
		}
	}

	public static class CustomRecipe {
		public String output;
		public long count;
		public String input;
	}

	public List<Tracked> tracked = new ArrayList<>();
	public List<CustomRecipe> customRecipes = new ArrayList<>();
	public Map<String, Long> sackTotals = new LinkedHashMap<>();
	public Map<String, Long> sackSyncedAt = new LinkedHashMap<>();
	public Map<String, ItemRate.Saved> rates = new LinkedHashMap<>();
	public Map<String, Map<String, Long>> storagePages = new LinkedHashMap<>();

	@Override
	public StructuredText getTitle() {
		return MoulConfigPlatform.wrap(Component.literal("§3Stash Notifier §7- Stash Tracker"));
	}

	@Override
	public void saveNow() {
		super.saveNow();
		save();
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static StashConfig instance;

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(StashNotifier.MOD_ID + ".json");
	}

	public static StashConfig get() {
		if (instance == null) load();
		return instance;
	}

	public static void load() {
		StashConfig cfg = null;
		if (Files.exists(file())) {
			try {
				JsonObject json = JsonParser.parseString(Files.readString(file(), StandardCharsets.UTF_8)).getAsJsonObject();
				migrate(json);
				cfg = GSON.fromJson(json, StashConfig.class);
			} catch (Exception e) {
				StashNotifier.LOGGER.error("Failed to read {}, using defaults", file(), e);
			}
		}
		if (cfg == null) cfg = new StashConfig();
		cfg.fixNulls();
		instance = cfg;
	}

	public static void save() {
		if (instance == null) return;
		try {
			Files.createDirectories(file().getParent());
			try (Writer w = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
				GSON.toJson(instance, w);
			}
		} catch (IOException e) {
			StashNotifier.LOGGER.error("Failed to save {}", file(), e);
		}
	}

	private static void migrate(JsonObject json) {
		JsonObject general = child(json, "general");
		JsonObject hud = child(json, "hud");
		move(json, "enabled", general, "enabled");
		move(json, "mode", general, "mode");
		move(json, "priceMode", general, "priceMode");
		move(json, "countInventory", general, "countInventory");
		move(json, "syncMessages", general, "syncMessages");
		move(json, "idleTimeoutSeconds", general, "idleTimeoutSeconds");
		move(json, "hudX", hud, "x");
		move(json, "hudY", hud, "y");
		move(json, "hudScale", hud, "scale");
		move(json, "hudBackground", hud, "background");
		JsonElement oldBg = hud.remove("background");
		if (oldBg != null && !hud.has("backgroundStyle") && oldBg.isJsonPrimitive() && !oldBg.getAsBoolean()) {
			hud.addProperty("backgroundStyle", Background.NONE.name());
		}
	}

	private static JsonObject child(JsonObject json, String key) {
		if (!json.has(key) || !json.get(key).isJsonObject()) json.add(key, new JsonObject());
		return json.getAsJsonObject(key);
	}

	private static void move(JsonObject from, String key, JsonObject to, String newKey) {
		JsonElement v = from.remove(key);
		if (v != null && !to.has(newKey)) to.add(newKey, v);
	}

	private void fixNulls() {
		if (general == null) general = new General();
		if (hud == null) hud = new Hud();
		if (items == null) items = new Items();
		if (general.mode == null) general.mode = Mode.SESSION;
		if (general.priceMode == null) general.priceMode = PriceMode.OFFER;
		if (general.idleTimeoutSeconds < 10) general.idleTimeoutSeconds = 180;
		if (hud.backgroundStyle == null) hud.backgroundStyle = Background.GREY;
		if (hud.scale < 0.25f || hud.scale > 4f) hud.scale = 1f;
		if (tracked == null) tracked = new ArrayList<>();
		tracked.removeIf(t -> t == null || t.name == null || t.name.isBlank());
		if (customRecipes == null) customRecipes = new ArrayList<>();
		customRecipes.removeIf(r -> r == null || r.output == null || r.input == null || r.count <= 0);
		if (sackTotals == null) sackTotals = new LinkedHashMap<>();
		if (sackSyncedAt == null) sackSyncedAt = new LinkedHashMap<>();
		if (rates == null) rates = new LinkedHashMap<>();
		if (storagePages == null) storagePages = new LinkedHashMap<>();
	}

	public Tracked findTracked(String name) {
		String k = Names.key(name);
		for (Tracked t : tracked) if (Names.key(t.name).equals(k)) return t;
		return null;
	}

	public List<Tracked> enabledTracked() {
		List<Tracked> out = new ArrayList<>();
		for (Tracked t : tracked) if (t.enabled) out.add(t);
		return out;
	}

	public List<CraftChains.Recipe> customRecipeList() {
		List<CraftChains.Recipe> out = new ArrayList<>();
		for (CustomRecipe r : customRecipes) out.add(new CraftChains.Recipe(r.output, r.count, r.input));
		return out;
	}
}
