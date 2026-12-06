package dev.sus.track;

import dev.sus.config.StashConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;

import java.util.Locale;

public final class SkyblockDetector {
	private static final int CHECK_EVERY_TICKS = 20;

	private static boolean onSkyblock;
	private static int ticks;

	private SkyblockDetector() {}

	public static void tick(Minecraft mc) {
		if (++ticks % CHECK_EVERY_TICKS != 0) return;
		onSkyblock = check(mc);
	}

	public static boolean onSkyblock() {
		return onSkyblock;
	}

	public static boolean active() {
		StashConfig.General cfg = StashConfig.get().general;
		return cfg.enabled && (!cfg.onlyOnSkyblock || onSkyblock);
	}

	private static boolean check(Minecraft mc) {
		var level = mc.level;
		if (mc.player == null || level == null) return false;
		ServerData server = mc.getCurrentServer();
		if (server == null || !isHypixel(server.ip)) return false;
		Objective sidebar = level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
		return sidebar != null && isSkyblockTitle(sidebar.getDisplayName().getString());
	}

	static boolean isHypixel(String ip) {
		if (ip == null) return false;
		String host = ip.toLowerCase(Locale.ROOT).trim();
		int colon = host.indexOf(':');
		if (colon >= 0) host = host.substring(0, colon);
		while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
		return host.equals("hypixel.net") || host.endsWith(".hypixel.net");
	}

	static boolean isSkyblockTitle(String title) {
		String plain = ChatFormatting.stripFormatting(title);
		if (plain == null) return false;
		String upper = plain.toUpperCase(Locale.ROOT).replace(" ", "");
		return upper.contains("SKYBLOCK") || upper.contains("SKIBLOCK");
	}
}
