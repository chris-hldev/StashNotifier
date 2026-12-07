package dev.sus.track;

import dev.sus.config.StashConfig;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class StorageReader {
	private static final int READ_INTERVAL_TICKS = 5;
	private static final int SETTLE_TICKS = 10;

	private StorageReader() {}

	public static void register() {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			int[] ticks = {0};
			ScreenEvents.afterTick(screen).register(s -> {
				int tick = ticks[0]++;
				if (tick < SETTLE_TICKS || tick % READ_INTERVAL_TICKS != 0) return;
				if (!SkyblockDetector.active() || !StashConfig.get().general.countStorage) return;
				String page = StorageText.pageKey(container.getTitle().getString());
				if (page == null) return;
				TrackerState.get().setStoragePage(page, read(container));
			});
		});
	}

	private static Map<String, Long> read(AbstractContainerScreen<?> screen) {
		Map<String, Long> items = new LinkedHashMap<>();
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof Inventory) continue;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String name = stack.getHoverName().getString();
			List<String> lore = new ArrayList<>();
			ItemLore itemLore = stack.get(DataComponents.LORE);
			if (itemLore != null) for (Component line : itemLore.lines()) lore.add(line.getString());
			String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
			if (!StorageText.isStoredItem(name, id, lore)) continue;
			items.merge(name, (long) stack.getCount(), Long::sum);
		}
		return items;
	}
}
