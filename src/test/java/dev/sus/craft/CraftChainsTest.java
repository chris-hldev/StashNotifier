package dev.sus.craft;

import dev.sus.util.Fmt;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CraftChainsTest {
	@Test
	void gemstoneChain() {
		CraftChains c = new CraftChains();
		assertEquals(80, c.baseCost("Flawed Ruby Gemstone", "Rough Ruby Gemstone"));
		assertEquals(512_000, c.baseCost("Flawless Ruby Gemstone", "Rough Ruby Gemstone"));
		assertEquals(2_560_000, c.baseCost("perfect ruby gemstone", "rough ruby gemstone"));
		assertEquals(6_400, c.baseCost("Flawless Ruby Gemstone", "Flawed Ruby Gemstone"));
	}

	@Test
	void unrelatedOrSelfIsUnknown() {
		CraftChains c = new CraftChains();
		assertEquals(-1, c.baseCost("Flawless Ruby Gemstone", "Mithril"));
		assertEquals(-1, c.baseCost("Mithril", "Mithril"));
		assertEquals(-1, c.baseCost("Nonexistent Thing", "Mithril"));
	}

	@Test
	void customOverridesBuiltIn() {
		CraftChains c = new CraftChains();
		c.setCustom(List.of(new CraftChains.Recipe("Enchanted Mithril", 100, "Mithril")));
		assertEquals(100, c.baseCost("Enchanted Mithril", "Mithril"));
	}

	@Test
	void ratiosComeFromTheLookup() {
		CraftChains c = new CraftChains();
		c.setLookup(name -> name.equalsIgnoreCase("Enchanted Flint") ? new CraftChains.Recipe("Enchanted Flint", 160, "Flint") : null);
		assertEquals(160, c.baseCost("Enchanted Flint", "Flint"));
		assertEquals(-1, c.baseCost("Enchanted Flint", "Gravel"));
	}

	@Test
	void suggestsOnlyRelatedTargets() {
		CraftChains c = new CraftChains();
		c.setLookup(name -> name.equalsIgnoreCase("Enchanted Flint") ? new CraftChains.Recipe("Enchanted Flint", 160, "Flint") : null);
		assertEquals(List.of("Enchanted Flint"), c.targetsFor("Flint"));
		assertEquals(List.of("Flawed Ruby Gemstone", "Fine Ruby Gemstone", "Flawless Ruby Gemstone", "Perfect Ruby Gemstone"),
			c.targetsFor("Rough Ruby Gemstone"));
	}

	@Test
	void amounts() {
		assertEquals(512_000, Fmt.parseAmount("512k"));
		assertEquals(1_500_000, Fmt.parseAmount("1.5m"));
		assertEquals(12_000, Fmt.parseAmount("12,000"));
		assertEquals(-1, Fmt.parseAmount("abc"));
		assertEquals("1.23M", Fmt.compact(1_234_567));
		assertEquals("512k", Fmt.compact(512_000));
		assertEquals("7", Fmt.compact(7));
		assertEquals("0", Fmt.compact(0));
		assertEquals("2.5", Fmt.compact(2.5));
	}
}
