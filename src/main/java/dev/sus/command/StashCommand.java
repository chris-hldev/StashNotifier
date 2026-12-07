package dev.sus.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dev.sus.client.StashNotifierClient;
import dev.sus.config.StashConfig;
import dev.sus.craft.RecipeService;
import dev.sus.gui.ConfigScreens;
import dev.sus.gui.TrackedItemsScreen;
import dev.sus.hud.HudEditScreen;
import dev.sus.price.PriceService;
import dev.sus.track.SkyblockDetector;
import dev.sus.track.TrackerState;
import dev.sus.util.Fmt;
import dev.sus.util.Names;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public final class StashCommand {
	private StashCommand() {}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> build(dispatcher));
	}

	private static void build(CommandDispatcher<FabricClientCommandSource> d) {
		d.register(literal("stash")
			.executes(c -> {
				StashNotifierClient.openNextTick(ConfigScreens::settings);
				return 1;
			})
			.then(literal("config").executes(c -> {
				StashNotifierClient.openNextTick(ConfigScreens::settings);
				return 1;
			}))
			.then(literal("items").executes(c -> {
				StashNotifierClient.openNextTick(TrackedItemsScreen::new);
				return 1;
			}))
			.then(literal("help").executes(c -> help(c.getSource())))

			.then(literal("add").then(argument("item", StringArgumentType.greedyString())
				.suggests(StashCommand::suggestAllItems)
				.executes(c -> add(c.getSource(), StringArgumentType.getString(c, "item")))))

			.then(literal("remove").then(argument("item", StringArgumentType.greedyString())
				.suggests(StashCommand::suggestTracked)
				.executes(c -> remove(c.getSource(), StringArgumentType.getString(c, "item")))))

			.then(literal("list").executes(c -> list(c.getSource())))

			.then(literal("enable").then(argument("item", StringArgumentType.greedyString())
				.suggests(StashCommand::suggestTracked)
				.executes(c -> setEnabled(c.getSource(), StringArgumentType.getString(c, "item"), true))))

			.then(literal("disable").then(argument("item", StringArgumentType.greedyString())
				.suggests(StashCommand::suggestTracked)
				.executes(c -> setEnabled(c.getSource(), StringArgumentType.getString(c, "item"), false))))

			.then(literal("goal").then(argument("amount", StringArgumentType.word())
				.then(argument("item", StringArgumentType.greedyString())
					.suggests(StashCommand::suggestTracked)
					.executes(c -> goal(c.getSource(), StringArgumentType.getString(c, "amount"),
						StringArgumentType.getString(c, "item"))))))

			.then(literal("set").then(argument("amount", StringArgumentType.word())
				.then(argument("item", StringArgumentType.greedyString())
					.suggests(StashCommand::suggestAllItems)
					.executes(c -> set(c.getSource(), StringArgumentType.getString(c, "amount"),
						StringArgumentType.getString(c, "item"))))))

			.then(literal("craft").then(argument("spec", StringArgumentType.greedyString())
				.suggests(StashCommand::suggestCraft)
				.executes(c -> craft(c.getSource(), StringArgumentType.getString(c, "spec")))))

			.then(literal("recipe")
				.executes(c -> recipeHelp(c.getSource()))
				.then(argument("spec", StringArgumentType.greedyString())
					.suggests(StashCommand::suggestRecipe)
					.executes(c -> recipe(c.getSource(), StringArgumentType.getString(c, "spec")))))

			.then(literal("compress")
				.executes(c -> err(c.getSource(), "Format: /stash compress <output> = <count> <input>"))
				.then(argument("spec", StringArgumentType.greedyString())
					.executes(c -> compress(c.getSource(), StringArgumentType.getString(c, "spec")))))

			.then(literal("mode")
				.then(literal("session").executes(c -> mode(c.getSource(), StashConfig.Mode.SESSION)))
				.then(literal("goal").executes(c -> mode(c.getSource(), StashConfig.Mode.GOAL))))

			.then(literal("price")
				.then(literal("offer").executes(c -> price(c.getSource(), StashConfig.PriceMode.OFFER)))
				.then(literal("insta").executes(c -> price(c.getSource(), StashConfig.PriceMode.INSTA)))
				.then(literal("npc").executes(c -> price(c.getSource(), StashConfig.PriceMode.NPC))))

			.then(literal("reset").executes(c -> {
				TrackerState.get().resetSession();
				return ok(c.getSource(), "Session reset.");
			}))

			.then(literal("session")
				.executes(c -> sessionStatus(c.getSource()))
				.then(literal("start").executes(c -> {
					TrackerState.get().startSession();
					ok(c.getSource(), "Session started. Everything you gain now shows on the HUD, even items you aren't tracking.");
					if (!SkyblockDetector.active()) {
						c.getSource().sendFeedback(Component.literal("  It will start counting once you're on SkyBlock.")
							.withStyle(ChatFormatting.YELLOW));
					}
					return 1;
				}))
				.then(literal("stop").executes(c -> {
					TrackerState state = TrackerState.get();
					if (!state.sessionRunning()) return err(c.getSource(), "No session is running. Start one with /stash session start.");
					sessionSummary(c.getSource(), "Session ended");
					state.stopSession();
					return 1;
				})))

			.then(literal("hud").executes(c -> {
				StashNotifierClient.openNextTick(HudEditScreen::new);
				return 1;
			}))

			.then(literal("toggle").executes(c -> {
				StashConfig cfg = StashConfig.get();
				cfg.general.enabled = !cfg.general.enabled;
				StashConfig.save();
				return ok(c.getSource(), "Tracker " + (cfg.general.enabled ? "enabled" : "disabled") + ".");
			}))

			.then(literal("refresh").executes(c -> {
				PriceService.refreshNow();
				return ok(c.getSource(), "Refreshing item list and prices…");
			}))
		);
	}

	private static int help(FabricClientCommandSource src) {
		src.sendFeedback(prefix().append(Component.literal("Commands:").withStyle(ChatFormatting.WHITE)));
		String[][] rows = {
			{"/stash", "open settings"},
			{"/stash items", "edit tracked items, goals and craft targets"},
			{"/stash add <item>", "track an item"},
			{"/stash remove <item>", "stop tracking"},
			{"/stash list", "show tracked items"},
			{"/stash enable|disable <item>", "turn a tracked item on or off without removing it"},
			{"/stash mode session|goal", "since-start gains or sack totals"},
			{"/stash goal <amount|clear> <item>", "e.g. /stash goal 512k Rough Ruby Gemstone"},
			{"/stash set <amount> <item>", "manually set a sack total"},
			{"/stash craft <item> > <target>", "show progress toward a crafted item"},
			{"/stash recipe [amount] <item>", "track the ingredients needed to craft an item"},
			{"/stash recipe off <item>", "stop ingredient tracking for an item"},
			{"/stash compress <output> = <n> <input>", "add a custom compression recipe"},
			{"/stash price offer|insta|npc", "price source for coins/h"},
			{"/stash session start|stop", "track everything you gain, even untracked items"},
			{"/stash session", "show what you've gained this session"},
			{"/stash reset", "reset session gains and timer"},
			{"/stash hud", "move/resize the HUD"},
			{"/stash toggle", "turn tracking on/off"},
		};
		for (String[] r : rows) {
			src.sendFeedback(Component.literal(" " + r[0]).withStyle(ChatFormatting.AQUA)
				.append(Component.literal(" - " + r[1]).withStyle(ChatFormatting.GRAY)));
		}
		src.sendFeedback(Component.literal(" Sack amounts are remembered whenever you open a sack menu (any way). Needs Hypixel's Sack Notifications setting ON.")
			.withStyle(ChatFormatting.DARK_GRAY));
		return 1;
	}

	private static int sessionStatus(FabricClientCommandSource src) {
		if (!TrackerState.get().sessionRunning()) {
			return ok(src, "No session is running. Start one with /stash session start, end it with /stash session stop.");
		}
		sessionSummary(src, "Session so far");
		return 1;
	}

	private static void sessionSummary(FabricClientCommandSource src, String title) {
		TrackerState state = TrackerState.get();
		long now = System.currentTimeMillis();
		ok(src, title + " (" + Fmt.duration(state.activeMs(now)) + " active):");
		var top = state.topSessionGains(10);
		if (top.isEmpty()) {
			src.sendFeedback(Component.literal(" Nothing gained yet.").withStyle(ChatFormatting.GRAY));
			return;
		}
		for (TrackerState.Entry e : top) {
			double rate = state.ratePerHour(e);
			src.sendFeedback(Component.literal(" " + e.name + ": ").withStyle(ChatFormatting.GOLD)
				.append(Component.literal("+" + Fmt.commas(e.sessionGain)).withStyle(ChatFormatting.GREEN))
				.append(Component.literal(rate > 0 ? "  " + Fmt.compact(rate) + "/h" : "").withStyle(ChatFormatting.GRAY)));
		}
	}

	private static int add(FabricClientCommandSource src, String item) {
		String name = canonicalName(item);
		if (name.isEmpty()) return err(src, "Give an item name.");
		StashConfig cfg = StashConfig.get();
		if (cfg.findTracked(name) != null) return err(src, name + " is already tracked.");
		cfg.tracked.add(new StashConfig.Tracked(name));
		StashConfig.save();
		ok(src, "Tracking " + name + ".");
		if (PriceService.idFor(name) == null && TrackerState.get().find(name) == null) {
			src.sendFeedback(Component.literal("  (Haven't seen that item yet; check the spelling matches the sack exactly.)")
				.withStyle(ChatFormatting.DARK_GRAY));
		}
		return 1;
	}

	private static int remove(FabricClientCommandSource src, String item) {
		StashConfig cfg = StashConfig.get();
		StashConfig.Tracked t = cfg.findTracked(item);
		if (t == null) return err(src, "Not tracking " + item + ".");
		cfg.tracked.remove(t);
		StashConfig.save();
		return ok(src, "Stopped tracking " + t.name + ".");
	}

	private static int setEnabled(FabricClientCommandSource src, String item, boolean on) {
		StashConfig.Tracked t = StashConfig.get().findTracked(item);
		if (t == null) return err(src, "Not tracking " + item + ".");
		if (t.enabled == on) return ok(src, t.name + " is already " + (on ? "on" : "off") + ".");
		t.enabled = on;
		StashConfig.save();
		return ok(src, on ? "Turned " + t.name + " on." : "Turned " + t.name + " off. Its goal and saved amounts are kept.");
	}

	private static int list(FabricClientCommandSource src) {
		StashConfig cfg = StashConfig.get();
		if (cfg.tracked.isEmpty()) return ok(src, "Nothing tracked. /stash add <item>");
		ok(src, "Tracked (" + cfg.general.mode.name().toLowerCase(Locale.ROOT) + " mode, "
			+ cfg.general.priceMode.name().toLowerCase(Locale.ROOT) + " prices):");
		for (StashConfig.Tracked t : cfg.tracked) {
			TrackerState.Entry e = TrackerState.get().entry(t.name);
			StringBuilder sb = new StringBuilder(" ").append(t.name)
				.append(t.enabled ? "" : " (Off)")
				.append(" - Session: +").append(Fmt.commas(e.sessionGain))
				.append("  Sacks: ").append(e.sackTotal == null ? "?" : Fmt.commas(e.sackTotal))
				.append("  Inv: ").append(Fmt.commas(e.invCount));
			if (t.goal != null) sb.append("  Goal: ").append(Fmt.commas(t.goal));
			if (t.craftTarget != null) sb.append("  Craft: ").append(t.craftTarget);
			src.sendFeedback(Component.literal(sb.toString()).withStyle(ChatFormatting.GRAY));
		}
		return 1;
	}

	private static int goal(FabricClientCommandSource src, String amountStr, String item) {
		StashConfig.Tracked t = trackedOrAdd(item);
		if (amountStr.equalsIgnoreCase("clear") || amountStr.equalsIgnoreCase("none")) {
			t.goal = null;
			StashConfig.save();
			return ok(src, "Cleared goal for " + t.name + ".");
		}
		long amount = Fmt.parseAmount(amountStr);
		if (amount <= 0) return err(src, "Bad amount: " + amountStr + " (try 5000, 512k, 1.5m)");
		t.goal = amount;
		StashConfig.get().general.mode = StashConfig.Mode.GOAL;
		StashConfig.save();
		ok(src, "Goal for " + t.name + ": " + Fmt.commas(amount) + " (switched to goal mode).");
		if (TrackerState.get().entry(t.name).sackTotal == null) {
			src.sendFeedback(Component.literal("  Open the sack holding it once so I know your current total.")
				.withStyle(ChatFormatting.YELLOW));
		}
		return 1;
	}

	private static int set(FabricClientCommandSource src, String amountStr, String item) {
		long amount = Fmt.parseAmount(amountStr);
		if (amount < 0) return err(src, "Bad amount: " + amountStr);
		String name = canonicalName(item);
		TrackerState.get().setSackTotal(name, amount, System.currentTimeMillis());
		return ok(src, "Set " + name + " sack amount to " + Fmt.commas(amount) + ".");
	}

	private static int craft(FabricClientCommandSource src, String spec) {
		String[] parts = spec.split(">", 2);
		StashConfig.Tracked t = trackedOrAdd(parts[0]);
		if (parts.length < 2 || parts[1].isBlank()) {
			t.craftTarget = null;
			StashConfig.save();
			return ok(src, "Cleared craft target for " + t.name + ".");
		}
		String target = Names.clean(parts[1]);
		long cost = StashNotifierClient.CRAFTS.baseCost(target, t.name);
		if (cost <= 0) {
			return err(src, "Don't know how " + target + " breaks down into " + t.name
				+ ". Add steps with /stash compress <output> = <n> <input>.");
		}
		t.craftTarget = target;
		StashConfig.save();
		return ok(src, "1 " + target + " = " + Fmt.commas(cost) + " " + t.name + ".");
	}

	private static int recipeHelp(FabricClientCommandSource src) {
		ok(src, "Track the ingredients for something that can't go in a sack (minions, gear...):");
		String[][] rows = {
			{"/stash recipe Acacia Minion I", "track ingredients for 1 craft"},
			{"/stash recipe 5 Acacia Minion I", "track ingredients for 5 crafts"},
			{"/stash recipe off Acacia Minion I", "back to normal tracking"},
		};
		for (String[] r : rows) {
			src.sendFeedback(Component.literal(" " + r[0]).withStyle(ChatFormatting.AQUA)
				.append(Component.literal(" - " + r[1]).withStyle(ChatFormatting.GRAY)));
		}
		src.sendFeedback(Component.literal(" Same as the Recipe button in /stash items.").withStyle(ChatFormatting.DARK_GRAY));
		return 1;
	}

	private static int recipe(FabricClientCommandSource src, String spec) {
		if (spec.contains("=")) return compress(src, spec);
		String rest = spec.trim();
		if (rest.isEmpty()) return recipeHelp(src);

		String lower = rest.toLowerCase(Locale.ROOT);
		if (lower.startsWith("off ") || lower.startsWith("auto ")) {
			boolean auto = lower.startsWith("auto ");
			String item = rest.substring(rest.indexOf(' ') + 1).trim();
			StashConfig.Tracked t = StashConfig.get().findTracked(item);
			if (t == null) return err(src, "Not tracking " + item + ".");
			t.ingredients = auto ? null : Boolean.FALSE;
			if (!auto) t.goal = null;
			StashConfig.save();
			return ok(src, auto ? "Ingredient tracking for " + t.name + " set to auto."
				: "Stopped ingredient tracking for " + t.name + ".");
		}

		Long wanted = null;
		int sp = rest.indexOf(' ');
		if (sp > 0) {
			long n = Fmt.parseAmount(rest.substring(0, sp));
			if (n > 0) {
				wanted = n;
				rest = rest.substring(sp + 1).trim();
			}
		}
		if (rest.isEmpty()) return recipeHelp(src);

		StashConfig.Tracked t = trackedOrAdd(rest);
		t.ingredients = Boolean.TRUE;
		t.craftTarget = null;
		t.goal = wanted;
		StashConfig.save();
		long crafts = wanted == null ? 1 : wanted;

		RecipeService.Resolved r = RecipeService.resolve(t.name);
		switch (r.status()) {
			case FOUND -> {
				ok(src, "Tracking ingredients for " + Fmt.commas(crafts) + "x " + t.name + ":");
				for (RecipeService.Ingredient i : r.ingredients().values()) {
					src.sendFeedback(Component.literal(" " + i.name() + ": ").withStyle(ChatFormatting.GRAY)
						.append(Component.literal(Fmt.commas((long) Math.ceil(i.perCraft() * crafts))).withStyle(ChatFormatting.WHITE)));
				}
				if (r.recipe().coins() > 0) {
					src.sendFeedback(Component.literal(" Coins: ").withStyle(ChatFormatting.GRAY)
						.append(Component.literal(Fmt.compact(r.recipe().coins() * crafts)).withStyle(ChatFormatting.GOLD)));
				}
			}
			case LOADING -> ok(src, "Tracking ingredients for " + Fmt.commas(crafts) + "x " + t.name
				+ ". Downloading the recipe, it'll appear on the HUD in a moment.");
			case UNKNOWN_ITEM -> err(src, "Don't know an item called " + t.name + ". Check the spelling (Tab completes names).");
			case NONE -> err(src, t.name + " has no known crafting recipe.");
		}
		return 1;
	}

	private static int compress(FabricClientCommandSource src, String spec) {
		String[] parts = spec.split("=", 2);
		if (parts.length < 2) return err(src, "Format: /stash compress <output> = <count> <input>");
		String output = Names.clean(parts[0]);
		String rhs = parts[1].trim();
		int sp = rhs.indexOf(' ');
		long count = sp > 0 ? Fmt.parseAmount(rhs.substring(0, sp)) : -1;
		if (output.isEmpty() || count <= 0) return err(src, "Format: /stash compress <output> = <count> <input>");
		String input = Names.clean(rhs.substring(sp + 1));

		StashConfig cfg = StashConfig.get();
		cfg.customRecipes.removeIf(r -> Names.key(r.output).equals(Names.key(output)));
		StashConfig.CustomRecipe r = new StashConfig.CustomRecipe();
		r.output = output;
		r.count = count;
		r.input = input;
		cfg.customRecipes.add(r);
		StashNotifierClient.CRAFTS.setCustom(cfg.customRecipeList());
		StashConfig.save();
		return ok(src, "Recipe: 1 " + output + " = " + Fmt.commas(count) + " " + input + ".");
	}

	private static int mode(FabricClientCommandSource src, StashConfig.Mode mode) {
		StashConfig.get().general.mode = mode;
		StashConfig.save();
		return ok(src, mode == StashConfig.Mode.GOAL
			? "Goal mode: showing sack totals (open /sacks to sync)."
			: "Session mode: showing gains since the session started.");
	}

	private static int price(FabricClientCommandSource src, StashConfig.PriceMode mode) {
		StashConfig.get().general.priceMode = mode;
		StashConfig.save();
		return ok(src, switch (mode) {
			case OFFER -> "Using Bazaar sell-offer prices.";
			case INSTA -> "Using Bazaar insta-sell prices.";
			case NPC -> "Using NPC sell prices.";
		});
	}

	private static StashConfig.Tracked trackedOrAdd(String item) {
		StashConfig cfg = StashConfig.get();
		StashConfig.Tracked t = cfg.findTracked(item);
		if (t == null) {
			t = new StashConfig.Tracked(canonicalName(item));
			cfg.tracked.add(t);
		}
		return t;
	}

	private static String canonicalName(String typed) {
		String clean = Names.clean(typed);
		TrackerState.Entry e = TrackerState.get().find(clean);
		if (e != null) return e.name;
		String k = Names.key(clean);
		for (String n : PriceService.knownNames()) if (Names.key(n).equals(k)) return n;
		return clean;
	}

	private static MutableComponent prefix() {
		return Component.literal("[Stash] ").withStyle(ChatFormatting.DARK_AQUA);
	}

	private static int ok(FabricClientCommandSource src, String msg) {
		src.sendFeedback(prefix().append(Component.literal(msg).withStyle(ChatFormatting.WHITE)));
		return 1;
	}

	private static int err(FabricClientCommandSource src, String msg) {
		src.sendError(prefix().append(Component.literal(msg).withStyle(ChatFormatting.RED)));
		return 0;
	}

	private static CompletableFuture<Suggestions> suggestAllItems(CommandContext<FabricClientCommandSource> c, SuggestionsBuilder b) {
		return suggest(b, b.getRemaining(), () -> {
			Map<String, String> names = new TreeMap<>();
			TrackerState.get().all().forEach(e -> names.put(Names.key(e.name), e.name));
			PriceService.knownNames().forEach(n -> names.putIfAbsent(Names.key(n), n));
			return names.values();
		});
	}

	private static CompletableFuture<Suggestions> suggestTracked(CommandContext<FabricClientCommandSource> c, SuggestionsBuilder b) {
		return suggest(b, b.getRemaining(), () -> StashConfig.get().tracked.stream().map(t -> t.name).toList());
	}

	private static CompletableFuture<Suggestions> suggestCraft(CommandContext<FabricClientCommandSource> c, SuggestionsBuilder b) {
		String rem = b.getRemaining();
		int gt = rem.indexOf('>');
		if (gt < 0) return suggestTracked(c, b);
		int start = gt + 1;
		while (start < rem.length() && rem.charAt(start) == ' ') start++;
		SuggestionsBuilder sub = b.createOffset(b.getStart() + start);
		return suggest(sub, rem.substring(start), () -> {
			Map<String, String> names = new TreeMap<>();
			StashNotifierClient.CRAFTS.outputs().forEach(n -> names.put(Names.key(n), n));
			return names.values();
		});
	}

	private static CompletableFuture<Suggestions> suggestRecipe(CommandContext<FabricClientCommandSource> c, SuggestionsBuilder b) {
		String rem = b.getRemaining();
		int sp = rem.indexOf(' ');
		if (sp > 0) {
			String first = rem.substring(0, sp).toLowerCase(Locale.ROOT);
			boolean toggle = first.equals("off") || first.equals("auto");
			if (toggle || Fmt.parseAmount(first) > 0) {
				SuggestionsBuilder sub = b.createOffset(b.getStart() + sp + 1);
				return toggle ? suggestTracked(c, sub) : suggestAllItems(c, sub);
			}
		}
		if ("off".startsWith(rem.toLowerCase(Locale.ROOT)) && !rem.isEmpty()) b.suggest("off");
		return suggestAllItems(c, b);
	}

	private static final int MAX_SUGGESTIONS = 60;

	private static CompletableFuture<Suggestions> suggest(SuggestionsBuilder b, String typed,
			Supplier<Iterable<String>> source) {
		String t = typed.toLowerCase(Locale.ROOT);
		int n = 0;
		for (String name : source.get()) {
			if (name.toLowerCase(Locale.ROOT).startsWith(t)) {
				b.suggest(name);
				if (++n >= MAX_SUGGESTIONS) break;
			}
		}
		if (n < MAX_SUGGESTIONS && t.length() >= 2) {
			for (String name : source.get()) {
				String lower = name.toLowerCase(Locale.ROOT);
				if (!lower.startsWith(t) && lower.contains(t)) {
					b.suggest(name);
					if (++n >= MAX_SUGGESTIONS) break;
				}
			}
		}
		return b.buildFuture();
	}
}
