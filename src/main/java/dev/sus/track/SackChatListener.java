package dev.sus.track;

import dev.sus.config.StashConfig;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.util.LinkedHashSet;
import java.util.Set;

public final class SackChatListener {
	private SackChatListener() {}

	public static void register() {
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (overlay) return true;
			StashConfig.General cfg = StashConfig.get().general;
			String plain = ChatFormatting.stripFormatting(message.getString());
			if (plain == null || !SackText.isSackMessage(plain)) return true;
			if (SkyblockDetector.active()) handle(message, plain);
			return !cfg.hideSackMessages;
		});
	}

	static void handle(Component message, String plain) {
		Set<String> hovers = new LinkedHashSet<>();
		collectHovers(message, hovers);
		if (hovers.isEmpty()) return;

		TrackerState state = TrackerState.get();
		long now = System.currentTimeMillis();
		SackPredictor.get().onMessage(now);
		boolean anyGain = false;
		for (String hover : hovers) {
			for (SackText.Delta d : SackText.parseHover(hover)) {
				if (state.applySackDelta(d.name(), d.amount(), now)) anyGain = true;
			}
		}
		if (anyGain) state.markActivity(now, SackText.windowSeconds(plain));
	}

	private static void collectHovers(Component c, Set<String> out) {
		HoverEvent hover = c.getStyle().getHoverEvent();
		if (hover instanceof HoverEvent.ShowText(Component value)) {
			out.add(value.getString());
		}
		for (Component sibling : c.getSiblings()) collectHovers(sibling, out);
	}
}
