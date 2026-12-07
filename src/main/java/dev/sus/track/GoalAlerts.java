package dev.sus.track;

import dev.sus.config.StashConfig;
import dev.sus.craft.IngredientProgress;
import dev.sus.craft.RecipeService;
import dev.sus.util.Fmt;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class GoalAlerts {
	private static final int CHECK_EVERY_TICKS = 10;
	private static final int WARMUP_TICKS = 20 * 10;

	private static final Map<String, Boolean> reached = new HashMap<>();
	private static ClientLevel lastLevel;
	private static int warmup;
	private static int ticks;

	private GoalAlerts() {}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null) {
			lastLevel = null;
			return;
		}
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			warmup = WARMUP_TICKS;
		}
		if (warmup > 0) warmup--;
		if (++ticks % CHECK_EVERY_TICKS != 0) return;

		StashConfig cfg = StashConfig.get();
		if (!SkyblockDetector.active()) return;
		long now = System.currentTimeMillis();
		for (StashConfig.Tracked t : cfg.enabledTracked()) {
			String key;
			boolean done;
			String detail;
			if (IngredientProgress.active(t)) {
				IngredientProgress p = IngredientProgress.of(t, now);
				if (p.status() != RecipeService.Status.FOUND) continue;
				key = t.name + "|craft|" + p.wanted();
				done = p.canCraft() >= p.wanted();
				detail = "Can craft " + Fmt.commas(p.wanted()) + "x " + t.name;
				checkIngredients(mc, cfg, t, p, done);
			} else {
				if (t.goal == null || t.goal <= 0) continue;
				Long total = TrackerState.get().entry(t.name).total();
				if (total == null) continue;
				key = t.name + "|goal|" + t.goal;
				done = total >= t.goal;
				detail = Fmt.commas(t.goal) + " " + t.name;
			}
			Boolean before = reached.put(key, done);
			if (done && Boolean.FALSE.equals(before) && warmup == 0) fire(mc, cfg, detail);
		}
	}

	private static void checkIngredients(Minecraft mc, StashConfig cfg, StashConfig.Tracked t, IngredientProgress p, boolean wholeDone) {
		List<IngredientProgress.Row> rows = p.rows();
		boolean[] done = new boolean[rows.size()];
		boolean played = false;
		for (int i = 0; i < rows.size(); i++) {
			IngredientProgress.Row row = rows.get(i);
			done[i] = row.done();
			boolean parentDone = false;
			for (int j = i - 1; j >= 0; j--) {
				if (rows.get(j).depth() < row.depth()) {
					parentDone = done[j];
					break;
				}
			}
			Boolean before = reached.put(t.name + "|ing|" + row.name() + "|" + p.wanted(), done[i]);
			if (!done[i] || !Boolean.FALSE.equals(before) || warmup > 0 || wholeDone || parentDone) continue;
			if (!cfg.general.ingredientAlerts || mc.player == null) continue;
			long need = Math.round(row.need());
			mc.player.sendSystemMessage(Component.literal("[Stash] ").withStyle(ChatFormatting.DARK_AQUA)
				.append(Component.literal(row.name()).withStyle(ChatFormatting.GOLD))
				.append(Component.literal(" is done (" + Fmt.commas(need) + "/" + Fmt.commas(need) + ") for ").withStyle(ChatFormatting.GREEN))
				.append(Component.literal(t.name).withStyle(ChatFormatting.GOLD))
				.append(Component.literal(".").withStyle(ChatFormatting.GREEN)));
			if (cfg.general.goalSound && !played) {
				played = true;
				mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.5f, 1.0f));
			}
		}
	}

	public static void preview() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		fire(mc, StashConfig.get(), "512,000 Rough Ruby Gemstone");
	}

	private static void fire(Minecraft mc, StashConfig cfg, String detail) {
		if (cfg.general.goalTitle) {
			mc.gui.hud.setTimes(10, 70, 20);
			mc.gui.hud.setSubtitle(Component.literal(detail).withStyle(ChatFormatting.GOLD));
			mc.gui.hud.setTitle(Component.literal("Goal Completed!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
		}
		if (cfg.general.goalSound) {
			mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f));
		}
		if (mc.player != null) {
			mc.player.sendSystemMessage(Component.literal("[Stash] ").withStyle(ChatFormatting.DARK_AQUA)
				.append(Component.literal("Goal Completed: ").withStyle(ChatFormatting.GREEN))
				.append(Component.literal(detail).withStyle(ChatFormatting.GOLD)));
		}
	}
}
