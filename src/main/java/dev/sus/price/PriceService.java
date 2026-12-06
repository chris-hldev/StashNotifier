package dev.sus.price;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.sus.StashNotifier;
import dev.sus.config.StashConfig;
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
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public final class PriceService {
	private static final String ITEMS_URL = "https://api.hypixel.net/v2/resources/skyblock/items";
	private static final String BAZAAR_URL = "https://api.hypixel.net/v2/skyblock/bazaar";
	private static final long BAZAAR_REFRESH_MS = 5 * 60_000;
	private static final long RETRY_MS = 60_000;
	private static final Path ITEMS_CACHE = FabricLoader.getInstance().getConfigDir()
		.resolve(StashNotifier.MOD_ID).resolve("items.json");

	private record Quick(double instaSell, double sellOffer) {}

	private static final HttpClient HTTP = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(10))
		.build();

	private static volatile Map<String, List<String>> idsByName = Map.of();
	private static volatile Map<String, String> displayNames = Map.of();
	private static volatile Map<String, String> namesById = Map.of();
	private static volatile Map<String, Double> npcPrices = Map.of();
	private static volatile Map<String, Quick> bazaar = Map.of();

	private static final AtomicBoolean itemsLoading = new AtomicBoolean();
	private static final AtomicBoolean bazaarLoading = new AtomicBoolean();
	private static volatile boolean itemsLoaded;
	private static volatile long nextBazaarFetch;
	private static volatile long nextItemsRetry;

	private PriceService() {}

	public static void init() {
		try {
			if (Files.exists(ITEMS_CACHE)) {
				parseItems(Files.readString(ITEMS_CACHE, StandardCharsets.UTF_8));
			}
		} catch (Exception e) {
			StashNotifier.LOGGER.warn("Ignoring unreadable items cache", e);
		}
		fetchItems();
	}

	public static void tick() {
		long now = System.currentTimeMillis();
		if (StashConfig.get().general.priceMode != StashConfig.PriceMode.NPC && now >= nextBazaarFetch) {
			fetchBazaar();
		}
		if (!itemsLoaded && now >= nextItemsRetry) {
			fetchItems();
		}
	}

	public static void refreshNow() {
		nextBazaarFetch = 0;
		fetchItems();
	}

	public static String idFor(String name) {
		List<String> ids = idsByName.get(Names.key(name));
		if (ids == null || ids.isEmpty()) return null;
		Map<String, Quick> bz = bazaar;
		for (String id : ids) if (bz.containsKey(id)) return id;
		return ids.getFirst();
	}

	public static double price(String name) {
		String id = idFor(name);
		if (id == null) return Double.NaN;
		return switch (StashConfig.get().general.priceMode) {
			case NPC -> npcPrices.getOrDefault(id, Double.NaN);
			case INSTA -> {
				Quick q = bazaar.get(id);
				yield q == null ? npcPrices.getOrDefault(id, Double.NaN) : q.instaSell();
			}
			case OFFER -> {
				Quick q = bazaar.get(id);
				yield q == null ? npcPrices.getOrDefault(id, Double.NaN) : q.sellOffer();
			}
		};
	}

	public static String nameFor(String id) {
		return id == null ? null : namesById.get(id);
	}

	public static Collection<String> knownNames() {
		return Collections.unmodifiableCollection(displayNames.values());
	}

	public static String status() {
		StashConfig.PriceMode mode = StashConfig.get().general.priceMode;
		boolean ready = mode == StashConfig.PriceMode.NPC ? !npcPrices.isEmpty() : !bazaar.isEmpty();
		return ready ? "" : "Loading prices...";
	}

	private static void fetchItems() {
		if (!itemsLoading.compareAndSet(false, true)) return;
		get(ITEMS_URL).whenComplete((body, err) -> {
			try {
				if (err != null || body == null) {
					StashNotifier.LOGGER.warn("Failed to fetch SkyBlock items: {}", err == null ? "empty body" : err.toString());
					nextItemsRetry = System.currentTimeMillis() + RETRY_MS;
					return;
				}
				parseItems(body);
				Files.createDirectories(ITEMS_CACHE.getParent());
				Files.writeString(ITEMS_CACHE, body, StandardCharsets.UTF_8);
			} catch (Exception e) {
				StashNotifier.LOGGER.warn("Failed to parse SkyBlock items", e);
				nextItemsRetry = System.currentTimeMillis() + RETRY_MS;
			} finally {
				itemsLoading.set(false);
			}
		});
	}

	private static void parseItems(String body) {
		JsonObject root = JsonParser.parseString(body).getAsJsonObject();
		if (!root.has("items")) return;
		Map<String, List<String>> ids = new HashMap<>();
		Map<String, String> names = new HashMap<>();
		Map<String, String> byId = new HashMap<>();
		Map<String, Double> npc = new HashMap<>();
		for (JsonElement el : root.getAsJsonArray("items")) {
			JsonObject item = el.getAsJsonObject();
			if (!item.has("id") || !item.has("name")) continue;
			String id = item.get("id").getAsString();
			String name = Names.clean(item.get("name").getAsString());
			if (name.isEmpty()) continue;
			String key = Names.key(name);
			ids.computeIfAbsent(key, k -> new ArrayList<>()).add(id);
			names.putIfAbsent(key, name);
			byId.put(id, name);
			if (item.has("npc_sell_price")) npc.put(id, item.get("npc_sell_price").getAsDouble());
		}
		idsByName = Map.copyOf(ids);
		displayNames = Map.copyOf(names);
		namesById = Map.copyOf(byId);
		npcPrices = Map.copyOf(npc);
		itemsLoaded = true;
	}

	private static void fetchBazaar() {
		if (!bazaarLoading.compareAndSet(false, true)) return;
		nextBazaarFetch = System.currentTimeMillis() + BAZAAR_REFRESH_MS;
		get(BAZAAR_URL).whenComplete((body, err) -> {
			try {
				if (err != null || body == null) {
					StashNotifier.LOGGER.warn("Failed to fetch Bazaar: {}", err == null ? "empty body" : err.toString());
					nextBazaarFetch = System.currentTimeMillis() + RETRY_MS;
					return;
				}
				JsonObject products = JsonParser.parseString(body).getAsJsonObject().getAsJsonObject("products");
				if (products == null) return;
				Map<String, Quick> out = new HashMap<>();
				for (Map.Entry<String, JsonElement> e : products.entrySet()) {
					JsonObject qs = e.getValue().getAsJsonObject().getAsJsonObject("quick_status");
					if (qs == null) continue;
					out.put(e.getKey(), new Quick(qs.get("sellPrice").getAsDouble(), qs.get("buyPrice").getAsDouble()));
				}
				bazaar = Map.copyOf(out);
			} catch (Exception e) {
				StashNotifier.LOGGER.warn("Failed to parse Bazaar", e);
				nextBazaarFetch = System.currentTimeMillis() + RETRY_MS;
			} finally {
				bazaarLoading.set(false);
			}
		});
	}

	private static java.util.concurrent.CompletableFuture<String> get(String url) {
		HttpRequest req = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(20))
			.header("User-Agent", "StashNotifier-Fabric-Mod")
			.GET()
			.build();
		return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString())
			.thenApply(r -> r.statusCode() == 200 ? r.body() : null);
	}
}
