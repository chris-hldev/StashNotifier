package dev.sus.craft;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sus.StashNotifier;
import dev.sus.price.PriceService;
import dev.sus.util.Names;
import net.fabricmc.loader.api.FabricLoader;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

public final class RecipeService {
	public enum Status { LOADING, FOUND, NONE, UNKNOWN_ITEM }

	public record Ingredient(String id, String name, double perCraft) {}

	public record Resolved(Status status, NeuRecipe recipe, Map<String, Ingredient> ingredients) {
		static Resolved of(Status s) {
			return new Resolved(s, null, Map.of());
		}
	}

	private static final String BASE = "https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/items/";
	private static final long CACHE_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000;
	private static final long RETRY_MS = 60_000;
	private static final Pattern SAFE_ID = Pattern.compile("[A-Z0-9_;\\-]+");

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private static final Map<String, Optional<JsonObject>> items = new ConcurrentHashMap<>();
	private static final Map<String, Long> pending = new ConcurrentHashMap<>();

	private RecipeService() {}

	private static final Map<String, Resolved> resolved = new ConcurrentHashMap<>();

	public static Resolved resolve(String itemName) {
		String key = Names.key(itemName);
		Resolved cached = resolved.get(key);
		if (cached != null && cached.ingredients().values().stream().noneMatch(i -> i.name().equals(prettify(i.id())))) {
			return cached;
		}
		Resolved r = compute(itemName);
		if (r.status() == Status.FOUND || r.status() == Status.NONE) resolved.put(key, r);
		return r;
	}

	private static Resolved compute(String itemName) {
		String id = PriceService.idFor(itemName);
		if (id == null) return Resolved.of(PriceService.knownNames().isEmpty() ? Status.LOADING : Status.UNKNOWN_ITEM);
		Optional<JsonObject> json = item(neuId(id));
		if (json == null) return Resolved.of(Status.LOADING);
		if (json.isEmpty()) return Resolved.of(Status.NONE);
		NeuRecipe recipe = NeuRecipe.parse(json.get());
		if (recipe == null) return Resolved.of(Status.NONE);

		Map<String, Ingredient> out = new LinkedHashMap<>();
		for (Map.Entry<String, Double> in : recipe.inputs().entrySet()) {
			out.put(in.getKey(), new Ingredient(in.getKey(), nameFor(in.getKey()), in.getValue() / recipe.outputCount()));
		}
		return new Resolved(Status.FOUND, recipe, out);
	}

	public record ItemInfo(String id, String name, NeuRecipe recipe, boolean vanilla) {}

	public static Optional<ItemInfo> info(String neuId) {
		Optional<JsonObject> json = item(neuId);
		if (json == null) return null;
		if (json.isEmpty()) return Optional.empty();
		JsonObject o = json.get();
		boolean vanilla = o.has("vanilla") && o.get("vanilla").isJsonPrimitive() && o.get("vanilla").getAsBoolean();
		return Optional.of(new ItemInfo(neuId, nameFor(neuId), NeuRecipe.parse(o), vanilla));
	}

	public static String neuIdForName(String itemName) {
		String id = PriceService.idFor(itemName);
		return id == null ? null : neuId(id);
	}

	public static CraftChains.Recipe compressionFor(String itemName) {
		String id = neuIdForName(itemName);
		if (id == null) return null;
		Optional<ItemInfo> info = info(id);
		if (info == null || info.isEmpty()) return null;
		NeuRecipe r = info.get().recipe();
		if (info.get().vanilla() || r == null || !r.type().equals("crafting") || r.inputs().size() != 1) return null;
		Map.Entry<String, Double> in = r.inputs().entrySet().iterator().next();
		long count = Math.round(in.getValue() / r.outputCount());
		if (count < 1) return null;
		return new CraftChains.Recipe(info.get().name(), count, nameFor(in.getKey()));
	}

	public static String nameFor(String neuId) {
		String name = PriceService.nameFor(neuId.replace('-', ':'));
		if (name == null) name = PriceService.nameFor(neuId);
		if (name != null) return name;
		Optional<JsonObject> json = item(neuId);
		if (json != null && json.isPresent() && json.get().has("displayname")) {
			String n = Names.clean(json.get().get("displayname").getAsString());
			if (!n.isEmpty()) return n;
		}
		return prettify(neuId);
	}

	static String neuId(String hypixelId) {
		return hypixelId.replace(':', '-');
	}

	public static String prettify(String id) {
		StringBuilder sb = new StringBuilder();
		for (String part : id.split("[_\\-]")) {
			if (part.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(part.charAt(0)).append(part.substring(1).toLowerCase(Locale.ROOT));
		}
		return sb.toString();
	}

	private static Optional<JsonObject> item(String neuId) {
		Optional<JsonObject> cached = items.get(neuId);
		if (cached != null) return cached;
		if (!SAFE_ID.matcher(neuId).matches()) {
			items.put(neuId, Optional.empty());
			return Optional.empty();
		}
		Long retryAt = pending.get(neuId);
		if (retryAt != null && System.currentTimeMillis() < retryAt) return null;
		pending.put(neuId, Long.MAX_VALUE);

		Path file = cacheDir().resolve(neuId + ".json");
		try {
			if (Files.exists(file) && System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis() < CACHE_MAX_AGE_MS) {
				items.put(neuId, Optional.of(JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject()));
				pending.remove(neuId);
				return items.get(neuId);
			}
		} catch (Exception e) {
			StashNotifier.LOGGER.warn("Ignoring unreadable recipe cache {}", file, e);
		}

		HttpRequest req = HttpRequest.newBuilder(URI.create(BASE + neuId + ".json"))
			.timeout(Duration.ofSeconds(20))
			.header("User-Agent", "StashNotifier-Fabric-Mod")
			.GET()
			.build();
		HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenComplete((res, err) -> {
			try {
				if (err != null || res == null) {
					pending.put(neuId, System.currentTimeMillis() + RETRY_MS);
					return;
				}
				if (res.statusCode() == 404) {
					items.put(neuId, Optional.empty());
				} else if (res.statusCode() == 200) {
					JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
					items.put(neuId, Optional.of(json));
					Files.createDirectories(file.getParent());
					Files.writeString(file, res.body(), StandardCharsets.UTF_8);
				} else {
					pending.put(neuId, System.currentTimeMillis() + RETRY_MS);
					return;
				}
				pending.remove(neuId);
			} catch (Exception e) {
				StashNotifier.LOGGER.warn("Failed to load recipe for {}", neuId, e);
				pending.put(neuId, System.currentTimeMillis() + RETRY_MS);
			}
		});
		return null;
	}

	private static Path cacheDir() {
		return FabricLoader.getInstance().getConfigDir().resolve(StashNotifier.MOD_ID).resolve("recipes");
	}
}
