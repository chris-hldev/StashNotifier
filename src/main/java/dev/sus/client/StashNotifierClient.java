package dev.sus.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.sus.StashNotifier;
import dev.sus.command.StashCommand;
import dev.sus.config.StashConfig;
import dev.sus.craft.CraftChains;
import dev.sus.gui.ConfigScreens;
import dev.sus.hud.HudEditScreen;
import dev.sus.hud.SackHud;
import dev.sus.price.PriceService;
import dev.sus.track.GoalAlerts;
import dev.sus.track.InventoryTracker;
import dev.sus.track.SackChatListener;
import dev.sus.track.SackGuiReader;
import dev.sus.track.TrackerState;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.function.Supplier;

public class StashNotifierClient implements ClientModInitializer {
	public static final CraftChains CRAFTS = new CraftChains();

	private static final int SAVE_INTERVAL_TICKS = 20 * 30;
	private static KeyMapping configKey;
	private static KeyMapping editHudKey;
	private static Supplier<Screen> pendingScreen;
	private static int ticks;

	@Override
	public void onInitializeClient() {
		StashConfig cfg = StashConfig.get();
		TrackerState.get().loadTotals(cfg.sackTotals, cfg.sackSyncedAt);
		CRAFTS.setCustom(cfg.customRecipeList());

		SackChatListener.register();
		SackGuiReader.register();
		StashCommand.register();
		PriceService.init();

		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, StashNotifier.id("sack_hud"),
			(graphics, delta) -> SackHud.render(graphics));

		KeyMapping.Category category = KeyMapping.Category.register(StashNotifier.id("main"));
		configKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.stashnotifier.config", InputConstants.UNKNOWN.getValue(), category));
		editHudKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.stashnotifier.edit_hud", InputConstants.UNKNOWN.getValue(), category));

		ClientTickEvents.END_CLIENT_TICK.register(StashNotifierClient::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> saveTotals());

		if (System.getenv("STASHNOTIFIER_SELFTEST") != null) {
			ClientLifecycleEvents.CLIENT_STARTED.register(StashNotifierClient::runSelfTest);
		}
	}

	private static int selfTestTicks = -1;

	private static void runSelfTest(Minecraft mc) {
		try {
			Screen settings = ConfigScreens.settings();
			settings.init(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
			Screen items = new dev.sus.gui.TrackedItemsScreen();
			items.init(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
			StashNotifier.LOGGER.info("SELFTEST OK: settings={}, items={}", settings.getClass().getSimpleName(),
				items.getClass().getSimpleName());
			selfTestTicks = 0;
		} catch (Throwable t) {
			StashNotifier.LOGGER.error("SELFTEST FAILED", t);
			mc.stop();
		}
	}

	private static void selfTestTick(Minecraft mc) {
		if (selfTestTicks < 0) return;
		selfTestTicks++;
		dev.sus.craft.RecipeService.Resolved r = dev.sus.craft.RecipeService.resolve("Acacia Minion I");
		boolean namesReady = r.ingredients().values().stream()
			.noneMatch(i -> i.name().equals(dev.sus.craft.RecipeService.prettify(i.id())));
		if ((r.status() == dev.sus.craft.RecipeService.Status.FOUND && namesReady) || selfTestTicks > 600) {
			StashNotifier.LOGGER.info("SELFTEST RECIPE {}: {}", r.status(), r.ingredients().values());
			selfTestTicks = -1;
			mc.stop();
		}
	}

	public static void openNextTick(Supplier<Screen> screen) {
		pendingScreen = screen;
	}

	private static void tick(Minecraft mc) {
		selfTestTick(mc);
		PriceService.tick();
		InventoryTracker.tick(mc);
		GoalAlerts.tick(mc);

		while (configKey.consumeClick()) {
			if (mc.gui.screen() == null) pendingScreen = ConfigScreens::settings;
		}
		while (editHudKey.consumeClick()) {
			if (mc.gui.screen() == null) pendingScreen = HudEditScreen::new;
		}
		if (pendingScreen != null && mc.gui.screen() == null) {
			Screen s = pendingScreen.get();
			pendingScreen = null;
			mc.gui.setScreen(s);
		}

		if (++ticks % SAVE_INTERVAL_TICKS == 0) saveTotals();
	}

	public static void saveTotals() {
		if (TrackerState.get().flushTotals(StashConfig.get())) StashConfig.save();
	}
}
