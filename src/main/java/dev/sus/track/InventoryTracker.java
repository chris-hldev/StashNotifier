package dev.sus.track;

import dev.sus.config.StashConfig;
import dev.sus.util.Names;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

public final class InventoryTracker {
	private static final int SCAN_INTERVAL_TICKS = 10;
	private static final int SETTLE_TICKS = 60;

	private static LocalPlayer lastPlayer;
	private static ClientLevel lastLevel;
	private static int settleTicks;
	private static boolean wasActive;
	private static int ticks;

	private InventoryTracker() {}

	public static void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.level == null) {
			lastPlayer = null;
			lastLevel = null;
			return;
		}
		if (player != lastPlayer || mc.level != lastLevel) {
			lastPlayer = player;
			lastLevel = mc.level;
			settleTicks = SETTLE_TICKS;
		}
		boolean active = SkyblockDetector.active();
		if (active && !wasActive) settleTicks = SETTLE_TICKS;
		wasActive = active;
		if (settleTicks > 0) settleTicks--;
		if (ticks++ % SCAN_INTERVAL_TICKS != 0) return;

		StashConfig cfg = StashConfig.get();
		TrackerState state = TrackerState.get();
		if (!active || !cfg.general.countInventory) {
			for (TrackerState.Entry e : state.all()) e.invCount = 0;
			return;
		}

		Map<String, Long> counts = new HashMap<>();
		Map<String, String> display = new HashMap<>();
		for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
			if (stack.isEmpty()) continue;
			String name = Names.clean(stack.getHoverName().getString());
			if (name.isEmpty()) continue;
			String key = Names.key(name);
			counts.merge(key, (long) stack.getCount(), Long::sum);
			display.putIfAbsent(key, name);
		}

		boolean countGains = settleTicks == 0 && mc.gui.screen() == null;
		long now = System.currentTimeMillis();
		boolean anyGain = false;

		for (TrackerState.Entry e : state.all()) {
			if (e.invCount > 0 && !counts.containsKey(Names.key(e.name))) {
				state.setInventoryCount(e, 0, countGains, now);
			}
		}
		for (Map.Entry<String, Long> c : counts.entrySet()) {
			TrackerState.Entry e = state.find(c.getKey());
			if (e == null) e = state.entry(display.get(c.getKey()));
			if (state.setInventoryCount(e, c.getValue(), countGains, now)) anyGain = true;
		}
		if (anyGain) state.markActivity(now, SCAN_INTERVAL_TICKS / 20 + 1);
	}
}
