package dev.sus.gui;

import dev.sus.config.StashConfig;
import dev.sus.hud.HudEditScreen;
import dev.sus.price.PriceService;
import dev.sus.track.TrackerState;
import io.github.notenoughupdates.moulconfig.gui.GuiContext;
import io.github.notenoughupdates.moulconfig.gui.GuiElementComponent;
import io.github.notenoughupdates.moulconfig.gui.MoulConfigEditor;
import io.github.notenoughupdates.moulconfig.platform.MoulConfigScreenComponent;
import io.github.notenoughupdates.moulconfig.processor.ConfigProcessorDriver;
import io.github.notenoughupdates.moulconfig.processor.MoulConfigProcessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ConfigScreens {
	private static MoulConfigEditor<StashConfig> editor;

	private ConfigScreens() {}

	public static Screen settings(Screen previous) {
		if (editor == null) {
			StashConfig cfg = StashConfig.get();
			MoulConfigProcessor<StashConfig> processor = MoulConfigProcessor.withDefaults(cfg);
			new ConfigProcessorDriver(processor).processConfig(cfg);
			editor = new MoulConfigEditor<>(processor);
		}
		return new MoulConfigScreenComponent(Component.literal("Stash Notifier"),
			new GuiContext(new GuiElementComponent(editor)), previous);
	}

	public static Screen settings() {
		return settings(null);
	}

	public static void openTrackedItems() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new TrackedItemsScreen(mc.gui.screen()));
	}

	public static void openHudEditor() {
		Minecraft mc = Minecraft.getInstance();
		mc.gui.setScreen(new HudEditScreen(mc.gui.screen()));
	}

	public static void resetSession() {
		TrackerState.get().resetSession();
	}

	public static void refreshPrices() {
		PriceService.refreshNow();
	}
}
