package dev.sus.track;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SackTextTest {
	@Test
	void detectsSackMessages() {
		assertTrue(SackText.isSackMessage("[Sacks] +108 items. (Last 8s.)"));
		assertTrue(SackText.isSackMessage("[Sacks] +1,204 items, -20 items. (Last 30s.)"));
		assertTrue(SackText.isSackMessage("[Sacks] -3 items. (Last 5s.)"));
		assertFalse(SackText.isSackMessage("[Sacks] something else"));
		assertFalse(SackText.isSackMessage("Player: [Sacks] +108 items."));
	}

	@Test
	void readsWindow() {
		assertEquals(8, SackText.windowSeconds("[Sacks] +108 items. (Last 8s.)"));
		assertEquals(0, SackText.windowSeconds("[Sacks] +108 items."));
	}

	@Test
	void parsesHoverLines() {
		String hover = """
			§aAdded items:
			  §a+64 §fRough Ruby Gemstone §7(Gemstone Sack)
			  §a+1,044 §f❤ Mithril §7(Mining Sack)
			§eThis data can take a while to update.""";
		List<SackText.Delta> d = SackText.parseHover(hover);
		assertEquals(2, d.size());
		assertEquals(new SackText.Delta("Rough Ruby Gemstone", 64, "Gemstone Sack"), d.get(0));
		assertEquals(new SackText.Delta("Mithril", 1044, "Mining Sack"), d.get(1));
	}

	@Test
	void parsesRemovals() {
		List<SackText.Delta> d = SackText.parseHover("Removed items:\n  -20 Enchanted Mithril (Mining Sack)");
		assertEquals(List.of(new SackText.Delta("Enchanted Mithril", -20, "Mining Sack")), d);
	}

	@Test
	void detectsSackKind() {
		assertEquals(SackText.SackKind.REGULAR, SackText.sackKind("Large Mining Sack"));
		assertEquals(SackText.SackKind.ENCHANTED, SackText.sackKind("Large Enchanted Mining Sack"));
		assertEquals(SackText.SackKind.ENCHANTED, SackText.sackKind("§6Large Enchanted Agronomy Sack"));
		assertNull(SackText.sackKind("Sack of Sacks"));
		assertNull(SackText.sackKind("Bazaar"));
	}

	@Test
	void parsesGuiLore() {
		assertEquals(12345, SackText.parseStored("§7Stored: §e12,345§7/20.1k"));
		assertEquals(1200, SackText.parseStored("Stored: 1.2k/20k"));
		assertEquals(-1, SackText.parseStored("Click to pickup!"));
		assertEquals(20160, SackText.parseStored("Stored: 20,160/20,160"));
		assertEquals(512, SackText.parseStored("  Items Stored: 512 / 20.1k"));
		assertEquals(-1, SackText.parseStored("Stored: none"));

		SackText.Tier t = SackText.parseGemTier("§7Rough: §a12,000");
		assertNotNull(t);
		assertEquals("Rough", t.tier());
		assertEquals(12000, t.amount());
		assertEquals("Rough Ruby Gemstone", SackText.gemItemName("Ruby Gemstones", "Rough"));
	}
}
