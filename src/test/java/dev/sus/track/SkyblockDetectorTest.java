package dev.sus.track;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SkyblockDetectorTest {
	@Test
	void recognisesHypixelAddresses() {
		assertTrue(SkyblockDetector.isHypixel("mc.hypixel.net"));
		assertTrue(SkyblockDetector.isHypixel("hypixel.net"));
		assertTrue(SkyblockDetector.isHypixel("Alpha.Hypixel.net:25565"));
		assertTrue(SkyblockDetector.isHypixel("mc.hypixel.net."));
		assertFalse(SkyblockDetector.isHypixel("hypixel.net.evil.com"));
		assertFalse(SkyblockDetector.isHypixel("nothypixel.net"));
		assertFalse(SkyblockDetector.isHypixel("localhost"));
		assertFalse(SkyblockDetector.isHypixel(null));
	}

	@Test
	void recognisesTheSkyblockSidebar() {
		assertTrue(SkyblockDetector.isSkyblockTitle("§e§lSKYBLOCK"));
		assertTrue(SkyblockDetector.isSkyblockTitle("SKYBLOCK CO-OP"));
		assertTrue(SkyblockDetector.isSkyblockTitle("SKYBLOCK ♲"));
		assertTrue(SkyblockDetector.isSkyblockTitle("SKIBLOCK"));
		assertFalse(SkyblockDetector.isSkyblockTitle("§e§lHYPIXEL"));
		assertFalse(SkyblockDetector.isSkyblockTitle("BED WARS"));
	}
}
