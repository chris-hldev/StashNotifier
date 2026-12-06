package dev.sus.craft;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NeuRecipeTest {
	private static JsonObject json(String s) {
		return JsonParser.parseString(s).getAsJsonObject();
	}

	@Test
	void craftingGridSumsIngredients() {
		NeuRecipe r = NeuRecipe.parse(json("""
			{"internalname":"ACACIA_GENERATOR_1","recipe":{"A1":"LOG_2:10","A2":"LOG_2:10","A3":"LOG_2:10",
			"B1":"LOG_2:10","B2":"WOOD_AXE:1","B3":"LOG_2:10","C1":"LOG_2:10","C2":"LOG_2:10","C3":"LOG_2:10"}}"""));
		assertNotNull(r);
		assertEquals("crafting", r.type());
		assertEquals(1, r.outputCount());
		assertEquals(Map.of("LOG_2", 80.0, "WOOD_AXE", 1.0), r.inputs());
	}

	@Test
	void emptySlotsAndOutputCount() {
		NeuRecipe r = NeuRecipe.parse(json("""
			{"recipe":{"A1":"WOOD:1","A2":"","A3":"","B1":"STICK:1","B2":"","B3":"","C1":"","C2":"","C3":"","count":4}}"""));
		assertEquals(4, r.outputCount());
		assertEquals(Map.of("WOOD", 1.0, "STICK", 1.0), r.inputs());
	}

	@Test
	void forgeRecipeWithCoins() {
		NeuRecipe r = NeuRecipe.parse(json("""
			{"recipes":[{"type":"forge","inputs":["TITANIUM_DRILL_4:1","SKYBLOCK_COIN:50000000","DIVAN_ALLOY:1"],"count":1}]}"""));
		assertEquals("forge", r.type());
		assertEquals(50_000_000, r.coins());
		assertEquals(Map.of("TITANIUM_DRILL_4", 1.0, "DIVAN_ALLOY", 1.0), r.inputs());
	}

	@Test
	void prefersCraftingOverOtherTypes() {
		NeuRecipe r = NeuRecipe.parse(json("""
			{"recipes":[{"type":"npc_shop","cost":["SKYBLOCK_COIN:100"]},{"type":"crafting","A1":"DIAMOND:3"}]}"""));
		assertEquals("crafting", r.type());
		assertEquals(Map.of("DIAMOND", 3.0), r.inputs());
	}

	@Test
	void noRecipe() {
		assertNull(NeuRecipe.parse(json("{\"internalname\":\"LOG_2\",\"displayname\":\"Acacia Log\"}")));
	}

	@Test
	void prettifiesIds() {
		assertEquals("Wood Axe", RecipeService.prettify("WOOD_AXE"));
		assertEquals("Log 2 1", RecipeService.prettify("LOG_2-1"));
		assertEquals("LOG_2-1", RecipeService.neuId("LOG_2:1"));
	}
}
