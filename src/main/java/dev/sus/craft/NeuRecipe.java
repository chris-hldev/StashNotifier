package dev.sus.craft;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record NeuRecipe(String type, int outputCount, Map<String, Double> inputs, double coins) {
	public static final String COINS_ID = "SKYBLOCK_COIN";
	private static final String[] GRID = {"A1", "A2", "A3", "B1", "B2", "B3", "C1", "C2", "C3"};

	public static NeuRecipe parse(JsonObject item) {
		if (item.has("recipe") && item.get("recipe").isJsonObject()) {
			NeuRecipe r = fromGrid(item.getAsJsonObject("recipe"), "crafting");
			if (r != null) return r;
		}
		if (!item.has("recipes")) return null;
		JsonElement el = item.get("recipes");
		JsonArray arr = el.isJsonArray() ? el.getAsJsonArray() : new JsonArray();
		if (el.isJsonObject()) arr.add(el);

		NeuRecipe fallback = null;
		for (JsonElement e : arr) {
			if (!e.isJsonObject()) continue;
			JsonObject o = e.getAsJsonObject();
			String type = o.has("type") ? o.get("type").getAsString() : "crafting";
			NeuRecipe r = o.has("A1") ? fromGrid(o, type) : fromList(o, type);
			if (r == null) continue;
			if (type.equals("crafting")) return r;
			if (fallback == null || (type.equals("forge") && !fallback.type().equals("forge"))) fallback = r;
		}
		return fallback;
	}

	private static NeuRecipe fromGrid(JsonObject o, String type) {
		Map<String, Double> inputs = new LinkedHashMap<>();
		double[] coins = {0};
		for (String slot : GRID) {
			if (!o.has(slot) || !o.get(slot).isJsonPrimitive()) continue;
			addIngredient(o.get(slot).getAsString(), inputs, coins);
		}
		if (inputs.isEmpty() && coins[0] == 0) return null;
		return new NeuRecipe(type, outputCount(o), inputs, coins[0]);
	}

	private static NeuRecipe fromList(JsonObject o, String type) {
		JsonArray list = null;
		for (String key : List.of("inputs", "cost", "ingredients")) {
			if (o.has(key) && o.get(key).isJsonArray()) {
				list = o.getAsJsonArray(key);
				break;
			}
		}
		if (list == null) return null;
		Map<String, Double> inputs = new LinkedHashMap<>();
		double[] coins = {0};
		for (JsonElement e : list) {
			if (e.isJsonPrimitive()) addIngredient(e.getAsString(), inputs, coins);
		}
		if (inputs.isEmpty() && coins[0] == 0) return null;
		return new NeuRecipe(type, outputCount(o), inputs, coins[0]);
	}

	private static int outputCount(JsonObject o) {
		try {
			return o.has("count") ? Math.max(1, o.get("count").getAsInt()) : 1;
		} catch (Exception e) {
			return 1;
		}
	}

	static void addIngredient(String raw, Map<String, Double> inputs, double[] coins) {
		if (raw == null || raw.isBlank()) return;
		String s = raw.trim();
		int colon = s.lastIndexOf(':');
		String id = colon > 0 ? s.substring(0, colon) : s;
		double amount = 1;
		if (colon > 0) {
			try {
				amount = Double.parseDouble(s.substring(colon + 1));
			} catch (NumberFormatException e) {
				id = s;
			}
		}
		if (amount <= 0) return;
		if (id.equals(COINS_ID)) coins[0] += amount;
		else inputs.merge(id, amount, Double::sum);
	}
}
