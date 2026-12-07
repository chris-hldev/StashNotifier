package dev.sus.config;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StashConfigMoulConfigTest {
	@Test
	void gsonRoundTripSkipsButtons() {
		Gson gson = new Gson();
		StashConfig cfg = new StashConfig();
		cfg.general.mode = StashConfig.Mode.GOAL;
		cfg.hud.x = 123;
		String json = gson.toJson(cfg);
		assertFalse(json.contains("resetSession"), json);
		StashConfig back = gson.fromJson(json, StashConfig.class);
		assertEquals(StashConfig.Mode.GOAL, back.general.mode);
		assertEquals(123, back.hud.x);
		assertNotNull(back.general.resetSession, "button runnables are re-created, not loaded");
	}

	@Test
	void migratesOldFlatLayout() throws Exception {
		JsonObject old = new JsonObject();
		old.addProperty("mode", "GOAL");
		old.addProperty("priceMode", "NPC");
		old.addProperty("hudX", 77);
		old.addProperty("hudScale", 1.5);
		var m = StashConfig.class.getDeclaredMethod("migrate", JsonObject.class);
		m.setAccessible(true);
		m.invoke(null, old);
		StashConfig cfg = new Gson().fromJson(old, StashConfig.class);
		assertEquals(StashConfig.Mode.GOAL, cfg.general.mode);
		assertEquals(StashConfig.PriceMode.NPC, cfg.general.priceMode);
		assertEquals(77, cfg.hud.x);
		assertEquals(1.5f, cfg.hud.scale);
	}

	@Test
	void migratesBackgroundToggle() throws Exception {
		var m = StashConfig.class.getDeclaredMethod("migrate", JsonObject.class);
		m.setAccessible(true);

		JsonObject off = new JsonObject();
		JsonObject hudOff = new JsonObject();
		hudOff.addProperty("background", false);
		off.add("hud", hudOff);
		m.invoke(null, off);
		assertEquals(StashConfig.Background.NONE, new Gson().fromJson(off, StashConfig.class).hud.backgroundStyle);

		JsonObject on = new JsonObject();
		JsonObject hudOn = new JsonObject();
		hudOn.addProperty("background", true);
		on.add("hud", hudOn);
		m.invoke(null, on);
		assertEquals(StashConfig.Background.GREY, new Gson().fromJson(on, StashConfig.class).hud.backgroundStyle);
	}

	@Test
	void oldTrackedItemsLoadAsOn() {
		String json = "{\"tracked\":[{\"name\":\"Flint\",\"goal\":100},{\"name\":\"Coal\",\"enabled\":false}]}";
		StashConfig cfg = new Gson().fromJson(json, StashConfig.class);
		assertTrue(cfg.tracked.get(0).enabled);
		assertFalse(cfg.tracked.get(1).enabled);
		assertEquals(1, cfg.enabledTracked().size());
		assertEquals("Flint", cfg.enabledTracked().get(0).name);
	}

}
