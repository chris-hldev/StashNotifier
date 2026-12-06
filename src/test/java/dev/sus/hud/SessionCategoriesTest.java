package dev.sus.hud;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SessionCategoriesTest {
	private static SessionCategories.ItemGain item(String name, long gain, double coins) {
		return new SessionCategories.ItemGain(name, gain, 0, coins);
	}

	private static List<String> names(SessionCategories.Category c) {
		return c.items().stream().map(SessionCategories.ItemGain::name).toList();
	}

	@Test
	void gemstoneMiningSession() {
		List<SessionCategories.Category> cats = SessionCategories.group(List.of(
			item("Rough Ruby Gemstone", 9_000, 600_000),
			item("Fine Jade Gemstone", 3, 300_000),
			item("Hard Stone", 20_000, 2_000),
			item("Mithril", 400, 50_000),
			item("Glacite", 50, 48_000)));
		assertEquals(List.of("Collections", "Gemstones", "Other Items"), cats.stream().map(SessionCategories.Category::name).toList());
		assertEquals(List.of("Mithril", "Glacite"), names(cats.get(0)));
		assertEquals(List.of("Rough Ruby Gemstone", "Fine Jade Gemstone"), names(cats.get(1)));
		assertEquals(List.of("Hard Stone"), names(cats.get(2)));
		assertEquals(9_003, cats.get(1).totalGain());
		assertEquals(900_000, cats.get(1).totalCoinsPerHour(), 1e-9);
	}

	@Test
	void exactlyOnePercentIsACollection() {
		List<SessionCategories.Category> cats = SessionCategories.group(List.of(
			item("Big", 1, 990), item("Edge", 1, 10)));
		assertEquals(1, cats.size());
		assertEquals(List.of("Big", "Edge"), names(cats.get(0)));
	}

	@Test
	void unpricedItemsAreOtherItems() {
		List<SessionCategories.Category> cats = SessionCategories.group(List.of(
			item("Priced", 1, 1_000), item("Unpriced", 500, Double.NaN)));
		assertEquals(List.of("Unpriced"), names(cats.get(1)));
	}

	@Test
	void everythingIsACollectionBeforePricesLoad() {
		List<SessionCategories.Category> cats = SessionCategories.group(List.of(
			item("Hard Stone", 20_000, Double.NaN), item("Mithril", 400, 0)));
		assertEquals(1, cats.size());
		assertEquals("Collections", cats.get(0).name());
		assertEquals(List.of("Hard Stone", "Mithril"), names(cats.get(0)));
	}

	@Test
	void emptyCategoriesAreDropped() {
		assertTrue(SessionCategories.group(List.of()).isEmpty());
		List<SessionCategories.Category> cats = SessionCategories.group(List.of(item("Flawless Amber Gemstone", 1, 5)));
		assertEquals(List.of("Gemstones"), cats.stream().map(SessionCategories.Category::name).toList());
	}

	@Test
	void recognisesGemstones() {
		assertTrue(SessionCategories.isGemstone("Perfect Onyx Gemstone"));
		assertFalse(SessionCategories.isGemstone("Gemstone Powder"));
		assertFalse(SessionCategories.isGemstone("Hard Stone"));
	}
}
