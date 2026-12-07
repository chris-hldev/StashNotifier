package dev.sus.track;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StorageTextTest {
	@Test
	void recognisesStoragePages() {
		assertEquals("Ender Chest 1", StorageText.pageKey("Ender Chest (1/9)"));
		assertEquals("Ender Chest 7", StorageText.pageKey("§8Ender Chest (7/9)"));
		assertEquals("Backpack 3", StorageText.pageKey("Jumbo Backpack (Slot #3)"));
		assertEquals("Backpack 12", StorageText.pageKey("Small Backpack (Slot #12)"));
	}

	@Test
	void otherMenusAreNotStorage() {
		assertNull(StorageText.pageKey("Storage"));
		assertNull(StorageText.pageKey("Ender Chest"));
		assertNull(StorageText.pageKey("Mining Sack"));
		assertNull(StorageText.pageKey(null));
	}

	@Test
	void skipsNavigationAndGlass() {
		assertTrue(StorageText.isStoredItem("Enchanted Flint", "flint", List.of("§9§lRARE")));
		assertFalse(StorageText.isStoredItem(" ", "black_stained_glass_pane", List.of()));
		assertFalse(StorageText.isStoredItem("Next Page", "arrow", List.of()));
		assertFalse(StorageText.isStoredItem("Go Back", "arrow", List.of("§7To Storage")));
		assertFalse(StorageText.isStoredItem("Ender Chest Page 2", "ender_chest", List.of("§eClick to open!")));
	}
}
