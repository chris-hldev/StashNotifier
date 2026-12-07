package dev.sus.track;

import dev.sus.StashNotifier;
import dev.sus.config.StashConfig;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public final class SackGuiReader {
	private static final int READ_INTERVAL_TICKS = 5;
	private static final int DUMP_AFTER_TICKS = 20;

	private SackGuiReader() {}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			int[] ticks = {0};
			int[] lastAnnounced = {0};
			boolean[] dumped = {false};
			ScreenEvents.afterTick(screen).register(s -> {
				StashConfig cfg = StashConfig.get();
				if (!SkyblockDetector.active()) return;
				int tick = ticks[0]++;
				if (tick % READ_INTERVAL_TICKS != 0) return;
				String title = container.getTitle().getString();
				int read = read(container);
				if (read > lastAnnounced[0]) {
					lastAnnounced[0] = read;
					announce(read, title);
				}
				if (cfg.general.dumpSackMenus && !dumped[0] && tick >= DUMP_AFTER_TICKS
					&& (read > 0 || SackText.sackKind(title) != null || StorageText.pageKey(title) != null)) {
					dumped[0] = true;
					dump(container, title);
				}
			});
		});
	}

	private static int read(AbstractContainerScreen<?> screen) {
		TrackerState state = TrackerState.get();
		long now = System.currentTimeMillis();
		String title = screen.getTitle().getString();
		boolean sackTitle = SackText.sackKind(title) != null;
		int count = 0;
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof Inventory) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore == null) continue;

			String name = stack.getHoverName().getString();
			for (Component line : lore.lines()) {
				String text = line.getString();
				long stored = SackText.parseStored(text);
				if (stored >= 0) {
					state.setSackTotal(name, stored, now);
					count++;
					break;
				}
				if (sackTitle) {
					SackText.Tier tier = SackText.parseGemTier(text);
					if (tier != null) {
						state.setSackTotal(SackText.gemItemName(name, tier.tier()), tier.amount(), now);
						count++;
					}
				}
			}
		}
		return count;
	}

	private static void announce(int count, String title) {
		if (!StashConfig.get().general.syncMessages) return;
		var player = Minecraft.getInstance().player;
		if (player == null) return;
		String clean = ChatFormatting.stripFormatting(title);
		SackText.SackKind kind = SackText.sackKind(title);
		String kindLabel = kind == SackText.SackKind.ENCHANTED ? "Enchanted Sack" : kind == SackText.SackKind.REGULAR ? "Sack" : "Menu";
		player.sendOverlayMessage(Component.literal("[Stash] ").withStyle(ChatFormatting.DARK_AQUA)
			.append(Component.literal(kindLabel + ": ").withStyle(ChatFormatting.GRAY))
			.append(Component.literal(clean).withStyle(ChatFormatting.YELLOW))
			.append(Component.literal(" - Saved " + count + " items").withStyle(ChatFormatting.GREEN)));
	}

	private static void dump(AbstractContainerScreen<?> screen, String title) {
		StringBuilder sb = new StringBuilder();
		sb.append("Title: ").append(title).append('\n');
		sb.append("Kind: ").append(SackText.sackKind(title)).append("\n\n");
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof Inventory) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			sb.append("[slot ").append(slot.index).append("] ").append(stack.getHoverName().getString())
				.append(" x").append(stack.getCount()).append('\n');
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore != null) {
				for (Component line : lore.lines()) {
					String text = line.getString();
					sb.append("    ").append(text);
					long stored = SackText.parseStored(text);
					if (stored >= 0) sb.append("    <- stored ").append(stored);
					sb.append('\n');
				}
			}
		}
		try {
			Path dir = FabricLoader.getInstance().getConfigDir().resolve(StashNotifier.MOD_ID).resolve("menu-dumps");
			Files.createDirectories(dir);
			String safe = ChatFormatting.stripFormatting(title).replaceAll("[^A-Za-z0-9 _-]", "").trim().replace(' ', '_');
			String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
			Path file = dir.resolve(stamp + "_" + (safe.isEmpty() ? "menu" : safe) + ".txt");
			Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
			var player = Minecraft.getInstance().player;
			if (player != null) {
				player.sendSystemMessage(Component.literal("[Stash] ").withStyle(ChatFormatting.DARK_AQUA)
					.append(Component.literal("Saved menu dump: ").withStyle(ChatFormatting.GRAY))
					.append(Component.literal(file.getFileName().toString()).withStyle(ChatFormatting.YELLOW)));
			}
		} catch (Exception e) {
			StashNotifier.LOGGER.warn("Failed to save menu dump", e);
		}
	}
}
